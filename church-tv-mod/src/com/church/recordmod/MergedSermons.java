package com.church.recordmod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Incrementally merges the official app and YBSTV feeds without dropping either. */
final class MergedSermons {
    static final int LOGOS=1,YBS=2;
    interface Source {
        List<Entry> load(int page)throws Exception;
        default boolean accepts(Entry entry){return true;}
    }
    static Source filtered(Source source,Filter filter){
        return new Source(){
            public List<Entry> load(int page)throws Exception{return source.load(page);}
            public boolean accepts(Entry entry){return filter.accepts(entry);}
        };
    }
    interface BoundedSource extends Source {int lastPage();void restoreLastPage(int page);}
    interface Progress {void update(int done,int total);}
    interface Cancel {boolean cancelled();}
    interface Filter {boolean accepts(Entry entry);}
    static final class Entry {
        final String id,title,date,thumbnail,streamUrl,detailUrl,category,alternateTitle;
        final int source;
        Entry(String id,String title,String date,String thumbnail,String streamUrl,String detailUrl,int source){
            this(id,title,date,thumbnail,streamUrl,detailUrl,source,"");
        }
        Entry(String id,String title,String date,String thumbnail,String streamUrl,String detailUrl,int source,String category){
            this(id,title,date,thumbnail,streamUrl,detailUrl,source,category,"");
        }
        Entry(String id,String title,String date,String thumbnail,String streamUrl,String detailUrl,int source,String category,String alternateTitle){
            this.id=id==null?"":id;this.title=title==null?"":title;this.date=date==null?"":date;
            this.thumbnail=thumbnail==null?"":thumbnail;this.streamUrl=streamUrl==null?"":streamUrl;
            this.detailUrl=detailUrl==null?"":detailUrl;this.source=source;this.category=category==null?"":category;
            this.alternateTitle=alternateTitle==null?"":alternateTitle;
        }
        String identity(){
            return id.matches("[0-9]+")?"seq:"+id:
                "title:"+title.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ")+"|"+date;
        }
        Entry merge(Entry other){
            String chosen=title.isEmpty()?other.title:title;
            String alternate=!alternateTitle.isEmpty()&&!alternateTitle.equals(chosen)?alternateTitle:
                !other.title.isEmpty()&&!other.title.equals(chosen)?other.title:other.alternateTitle;
            return new Entry(id.isEmpty()?other.id:id,title.isEmpty()?other.title:title,
                date.isEmpty()?other.date:date,thumbnail.isEmpty()?other.thumbnail:thumbnail,
                streamUrl.isEmpty()?other.streamUrl:streamUrl,
                detailUrl.isEmpty()?other.detailUrl:detailUrl,source|other.source,
                category.isEmpty()?other.category:category,alternate);
        }
    }
    static final class Batch {
        final List<Entry> entries;final boolean more,searching,initialPending,autoMore;
        final int failures,pagesChecked,archivesChecked,archivesTotal;
        Batch(List<Entry> entries,boolean more,boolean searching,int failures,boolean initialPending,boolean autoMore,
              int pagesChecked,int archivesChecked,int archivesTotal){
            this.entries=entries;this.more=more;this.searching=searching;this.failures=failures;
            this.initialPending=initialPending;this.autoMore=autoMore;this.pagesChecked=pagesChecked;
            this.archivesChecked=archivesChecked;this.archivesTotal=archivesTotal;
        }
    }
    private static final class Cursor {
        final Source source;final List<Entry> buffer=new ArrayList<>();
        int page=1,initialEmitted;boolean ended,failed,deferred,pending;String lastPage="";
        volatile long startedNanos;volatile int activePage;long scheduledNanos;
        final Map<Integer,Future<List<Entry>>> pages=new HashMap<>();
        Cursor(Source source){this.source=source;}
    }
    private static final class PageResult {
        final List<Entry> entries;final String signature;final boolean ended,failed;final int nextPage;
        PageResult(List<Entry> entries,String signature,boolean ended,int nextPage,boolean failed){
            this.entries=entries;this.signature=signature;this.ended=ended;this.nextPage=nextPage;this.failed=failed;
        }
    }
    private static final Pattern DATE=Pattern.compile("(19[0-9]{2}|20[0-9]{2})[.\\-/]?([01][0-9])?[.\\-/]?([0-3][0-9])?");
    private static final Comparator<Entry> NEWEST=(a,b)->{
        long first=dateKey(a.date),second=dateKey(b.date);
        if(first!=second)return first>second?-1:1;
        // The app API already has a direct media address; prefer it on ties.
        return Integer.compare((b.source&LOGOS),(a.source&LOGOS));
    };
    private final List<Cursor> cursors=new ArrayList<>();
    private final Map<String,Entry> seen=new HashMap<>();
    private final Map<Future<PageResult>,Cursor> pending=new HashMap<>();
    private final ExecutorService pool;
    private final ExecutorService pagePool;
    private final ExecutorCompletionService<PageResult> completed;
    private final int year;
    private final Filter filter;
    private final boolean filteredSearch;
    private final long sourceTimeoutNanos;
    private volatile boolean closed;
    MergedSermons(List<Source> sources,int year){
        this(sources,year,null);
    }
    MergedSermons(List<Source> sources,int year,Filter filter){
        this(sources,year,filter,false);
    }
    MergedSermons(List<Source> sources,int year,Filter filter,boolean filteredSearch){
        this(sources,year,filter,filteredSearch,15000);
    }
    MergedSermons(List<Source> sources,int year,Filter filter,boolean filteredSearch,long timeoutMs){
        this.year=year;this.filter=filter;for(Source s:sources)cursors.add(new Cursor(s));
        this.filteredSearch=filteredSearch;
        this.sourceTimeoutNanos=TimeUnit.MILLISECONDS.toNanos(Math.max(1,timeoutMs));
        // All categories can start together; one extra worker allows a retry
        // while a cancelled network request is still winding down.
        pool=Executors.newFixedThreadPool(Math.min(14,Math.max(2,cursors.size()+1)),r->{
            Thread worker=new Thread(r,"LogosboxSermonSource");worker.setDaemon(true);return worker;
        });
        boolean archive=false;for(Source source:sources)if(source instanceof ArchivePageOrder)archive=true;
        int pageWorkers=archive?Math.min(24,Math.max(4,cursors.size()*2)):
            Math.min(16,Math.max(4,cursors.size()+3));
        pagePool=Executors.newFixedThreadPool(pageWorkers,r->{
            Thread worker=new Thread(r,"LogosboxSermonPage");worker.setDaemon(true);return worker;
        });
        completed=new ExecutorCompletionService<>(pool);
    }
    static int compareNewest(Entry a,Entry b){return NEWEST.compare(a,b);}
    static int yearOf(String date){
        if(date==null)return 0;
        Matcher m=DATE.matcher(date);
        if(!m.find())return 0;
        try{return Integer.parseInt(m.group(1));}catch(Exception ignored){return 0;}
    }
    private static long dateKey(String date){
        if(date==null)return 0;
        Matcher m=DATE.matcher(date);if(!m.find())return 0;
        try{return Long.parseLong(m.group(1))*10000L+
            (m.group(2)==null?0:Integer.parseInt(m.group(2)))*100L+
            (m.group(3)==null?0:Integer.parseInt(m.group(3)));
        }catch(Exception ignored){return 0;}
    }
    synchronized Batch next(int maximum,Progress progress,Cancel cancel)throws InterruptedException{
        return next(maximum,progress,cancel,true);
    }
    synchronized Batch next(int maximum,Progress progress,Cancel cancel,boolean retryFailures)throws InterruptedException{
        if(maximum<1)throw new IllegalArgumentException("Invalid page size");
        List<Entry> result=new ArrayList<>();
        if(closed)return new Batch(result,false,false,0,false,false,0,0,0);
        for(Cursor c:cursors){if(retryFailures)c.failed=false;c.deferred=false;}
        long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(500);
        long coalesceUntil=0;
        while(result.size()<maximum&&!closed&&!cancelled(cancel)){
            expireSlowSources(progress);
            scheduleHeads(cancel);
            Future<PageResult> ready;
            while((ready=completed.poll())!=null)consume(ready,progress);
            boolean initialPending=hasInitialPending();
            Cursor best=bestHead(initialPending);
            if(best!=null){
                if(result.isEmpty()&&initialPending){
                    if(coalesceUntil==0)coalesceUntil=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(80);
                    long wait=Math.min(deadline,coalesceUntil)-System.nanoTime();
                    if(wait>0){
                        ready=completed.poll(wait,TimeUnit.NANOSECONDS);
                        if(ready!=null){consume(ready,progress);continue;}
                    }
                }
                Entry item=best.buffer.remove(0);
                if(initialPending)best.initialEmitted++;
                String identity=item.identity();
                for(Cursor c:cursors){
                    if(c==best)continue;
                    while(!c.buffer.isEmpty()&&identity.equals(c.buffer.get(0).identity()))
                        item=item.merge(c.buffer.remove(0));
                }
                Entry previous=seen.get(identity);
                if(previous==null){seen.put(identity,item);result.add(item);}
                else{
                    Entry merged=previous.merge(item);
                    if(!sameEntry(previous,merged)){seen.put(identity,merged);result.add(merged);}
                }
                continue;
            }
            if(pending.isEmpty()||!result.isEmpty())break;
            long wait=deadline-System.nanoTime();
            if(wait<=0)break;
            ready=completed.poll(Math.min(wait,TimeUnit.MILLISECONDS.toNanos(100)),TimeUnit.NANOSECONDS);
            if(ready!=null)consume(ready,progress);
        }
        int failures=0,pagesChecked=0,archivesChecked=0,archivesTotal=0;
        boolean more=false,searching=false,initialPending=false,autoMore=false;
        for(Cursor c:cursors){
            pagesChecked+=Math.max(0,c.page-1);
            if(c.source instanceof ArchivePageOrder){
                archivesTotal++;ArchivePageOrder archive=(ArchivePageOrder)c.source;
                if(archive.oldestChecked()&&(c.page>2||(archive.singlePage()&&c.page>1))&&c.buffer.isEmpty())archivesChecked++;
            }
            if(c.failed)failures++;
            if(c.deferred||c.pending)searching=true;
            if(c.pending&&c.page==1)initialPending=true;
            if(!c.ended||!c.buffer.isEmpty())more=true;
            if(!c.failed&&(!c.ended||!c.buffer.isEmpty()))autoMore=true;
        }
        if(!more)close();
        return new Batch(result,more,searching,failures,initialPending,autoMore,pagesChecked,archivesChecked,archivesTotal);
    }
    private Cursor bestHead(boolean initialPending){
        Cursor best=null;
        for(Cursor c:cursors)if(!c.buffer.isEmpty()&&(!initialPending||c.initialEmitted<4)&&
            (best==null||NEWEST.compare(c.buffer.get(0),best.buffer.get(0))<0))best=c;
        return best;
    }
    private boolean hasInitialPending(){
        for(Cursor c:cursors)if(c.pending&&c.page==1)return true;
        return false;
    }
    private void scheduleHeads(Cancel cancel){
        for(Cursor c:cursors)if(!closed&&c.buffer.isEmpty()&&!c.ended&&!c.failed&&!c.deferred&&!c.pending){
            final int page=c.page;final String previous=c.lastPage;
            c.pending=true;c.scheduledNanos=System.nanoTime();c.startedNanos=0;
            try{
                Future<PageResult> future=completed.submit(()->{
                    c.startedNanos=System.nanoTime();return readPage(c,page,previous,cancel);
                });
                pending.put(future,c);
            }catch(java.util.concurrent.RejectedExecutionException error){c.pending=false;c.failed=true;}
        }
    }
    private PageResult readPage(Cursor cursor,int page,String previous,Cancel cancel)throws Exception{
        int limit=(year!=0||filteredSearch)?3:1;
        int initialPage=page;String signature=previous;long start=System.nanoTime();
        for(int i=0;i<limit;i++){
            if(closed||cancelled(cancel))throw new InterruptedException();
            List<Entry> received;
            try{received=fetchPage(cursor,page);}
            catch(Exception error){
                if(page>initialPage)return new PageResult(new ArrayList<>(),signature,false,page,true);
                throw error;
            }
            if(received==null)throw new IllegalStateException("Empty source response");
            List<Entry> valid=new ArrayList<>();for(Entry e:received)if(e!=null)valid.add(e);
            if(valid.isEmpty())return new PageResult(valid,signature,true,page,false);
            String nextSignature=valid.size()+"|"+valid.get(0).identity()+"|"+valid.get(valid.size()-1).identity();
            if(nextSignature.equals(signature))throw new IllegalStateException("Repeated source page");
            signature=nextSignature;page++;
            List<Entry> matches=new ArrayList<>();
            for(Entry entry:valid)if((year==0||yearOf(entry.date)==year)&&
                (filter==null||filter.accepts(entry))&&cursor.source.accepts(entry))matches.add(entry);
            if(!matches.isEmpty()){
                Collections.sort(matches,NEWEST);
                return new PageResult(matches,signature,false,page,false);
            }
            if(System.nanoTime()-start>TimeUnit.MILLISECONDS.toNanos(1500))break;
        }
        return new PageResult(new ArrayList<>(),signature,false,page,false);
    }
    private List<Entry> fetchPage(Cursor c,int page)throws Exception{
        c.activePage=page;
        Future<List<Entry>> future;
        synchronized(c){
            int window=page>1&&c.source instanceof ArchivePageOrder?4:
                (year!=0||filteredSearch)&&page>1?2:1;
            for(int number=page;number<page+window;number++)if(!c.pages.containsKey(number)){
                final int target=number;
                c.pages.put(number,pagePool.submit(()->c.source.load(target)));
            }
            future=c.pages.get(page);
        }
        try{
            List<Entry> result=future.get();
            synchronized(c){if(c.pages.get(page)==future)c.pages.remove(page);}
            return result;
        }catch(java.util.concurrent.ExecutionException error){
            synchronized(c){
                if(c.pages.get(page)==future)c.pages.remove(page);
                // Later pages may have been prefetched under a now-invalid
                // archive ordering; retry them under the current ordering.
                for(Future<List<Entry>> pendingPage:c.pages.values())pendingPage.cancel(true);
                c.pages.clear();
            }
            Throwable cause=error.getCause();
            if(cause instanceof Exception)throw (Exception)cause;
            throw new IllegalStateException("목록 페이지를 불러오지 못했습니다",cause);
        }
    }
    private void consume(Future<PageResult> future,Progress progress){
        Cursor c=pending.remove(future);if(c==null)return;
        c.pending=false;
        try{
            PageResult page=future.get();
            c.page=page.nextPage;c.lastPage=page.signature;
            if(page.ended)c.ended=true;
            else{
                c.buffer.addAll(page.entries);c.failed=page.failed;
                if(c.buffer.isEmpty())c.deferred=true;
            }
        }catch(Exception error){c.failed=true;}
        if(progress!=null){
            int done=0;for(Cursor cursor:cursors)if(cursor.page>1||cursor.ended||cursor.failed)done++;
            progress.update(done,cursors.size());
        }
    }
    private void expireSlowSources(Progress progress){
        long now=System.nanoTime();boolean expired=false;
        java.util.Iterator<Map.Entry<Future<PageResult>,Cursor>> it=pending.entrySet().iterator();
        while(it.hasNext()){
            Map.Entry<Future<PageResult>,Cursor> entry=it.next();Cursor c=entry.getValue();
            if(entry.getKey().isDone())continue;
            long started=c.startedNanos==0?c.scheduledNanos:c.startedNanos;
            if(now-started>=sourceTimeoutNanos){
                it.remove();c.pending=false;c.failed=true;entry.getKey().cancel(true);
                synchronized(c){
                    Future<List<Entry>> page=c.pages.remove(c.activePage);
                    if(page!=null&&!page.isDone())page.cancel(true);
                }
                expired=true;
            }
        }
        if(expired&&progress!=null){
            int done=0;for(Cursor c:cursors)if(c.page>1||c.ended||c.failed)done++;
            progress.update(done,cursors.size());
        }
    }
    static boolean sameEntry(Entry a,Entry b){
        return a.source==b.source&&a.id.equals(b.id)&&a.title.equals(b.title)&&a.date.equals(b.date)&&
            a.thumbnail.equals(b.thumbnail)&&a.streamUrl.equals(b.streamUrl)&&
            a.detailUrl.equals(b.detailUrl)&&a.category.equals(b.category)&&a.alternateTitle.equals(b.alternateTitle);
    }
    void close(){
        closed=true;pool.shutdownNow();pagePool.shutdownNow();
    }
    private static boolean cancelled(Cancel cancel){
        return Thread.currentThread().isInterrupted()||(cancel!=null&&cancel.cancelled());
    }
}
