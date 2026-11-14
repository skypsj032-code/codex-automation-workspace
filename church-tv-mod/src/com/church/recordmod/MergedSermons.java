package com.church.recordmod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Incrementally merges the official app and YBSTV feeds without dropping either. */
final class MergedSermons {
    static final int LOGOS=1,YBS=2;
    interface Source {List<Entry> load(int page)throws Exception;}
    interface Progress {void update(int done,int total);}
    interface Cancel {boolean cancelled();}
    interface Filter {boolean accepts(Entry entry);}
    static final class Entry {
        final String id,title,date,thumbnail,streamUrl,detailUrl,category;
        final int source;
        Entry(String id,String title,String date,String thumbnail,String streamUrl,String detailUrl,int source){
            this(id,title,date,thumbnail,streamUrl,detailUrl,source,"");
        }
        Entry(String id,String title,String date,String thumbnail,String streamUrl,String detailUrl,int source,String category){
            this.id=id==null?"":id;this.title=title==null?"":title;this.date=date==null?"":date;
            this.thumbnail=thumbnail==null?"":thumbnail;this.streamUrl=streamUrl==null?"":streamUrl;
            this.detailUrl=detailUrl==null?"":detailUrl;this.source=source;this.category=category==null?"":category;
        }
        String identity(){
            return id.matches("[0-9]+")?"seq:"+id:
                "title:"+title.toLowerCase(Locale.ROOT).trim().replaceAll("\\s+"," ")+"|"+date;
        }
        Entry merge(Entry other){
            return new Entry(id.isEmpty()?other.id:id,title.isEmpty()?other.title:title,
                date.isEmpty()?other.date:date,thumbnail.isEmpty()?other.thumbnail:thumbnail,
                streamUrl.isEmpty()?other.streamUrl:streamUrl,
                detailUrl.isEmpty()?other.detailUrl:detailUrl,source|other.source,
                category.isEmpty()?other.category:category);
        }
    }
    static final class Batch {
        final List<Entry> entries;final boolean more,searching;final int failures;
        Batch(List<Entry> entries,boolean more,boolean searching,int failures){
            this.entries=entries;this.more=more;this.searching=searching;this.failures=failures;
        }
    }
    private static final class Cursor {
        final Source source;final List<Entry> buffer=new ArrayList<>();
        int page=1;boolean ended,failed,deferred;String lastPage="";
        Cursor(Source source){this.source=source;}
    }
    private static final Pattern DATE=Pattern.compile("(19[0-9]{2}|20[0-9]{2})[.\\-/]?([01][0-9])?[.\\-/]?([0-3][0-9])?");
    private static final Comparator<Entry> NEWEST=(a,b)->{
        long first=dateKey(a.date),second=dateKey(b.date);
        if(first!=second)return first>second?-1:1;
        // The app API already has a direct media address; prefer it on ties.
        return Integer.compare((b.source&LOGOS),(a.source&LOGOS));
    };
    private final List<Cursor> cursors=new ArrayList<>();
    private final Set<String> seen=new HashSet<>();
    private final int year;
    private final Filter filter;
    MergedSermons(List<Source> sources,int year){
        this(sources,year,null);
    }
    MergedSermons(List<Source> sources,int year,Filter filter){
        this.year=year;this.filter=filter;for(Source s:sources)cursors.add(new Cursor(s));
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
        if(maximum<1)throw new IllegalArgumentException("Invalid page size");
        List<Entry> result=new ArrayList<>();
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(4,Math.max(1,cursors.size())));
        try{
            for(Cursor c:cursors){c.failed=false;c.deferred=false;}
            while(result.size()<maximum&&!cancelled(cancel)){
                fillHeads(pool,progress,cancel);
                if(cancelled(cancel))break;
                Cursor best=null;
                for(Cursor c:cursors)if(!c.buffer.isEmpty()&&
                    (best==null||NEWEST.compare(c.buffer.get(0),best.buffer.get(0))<0))best=c;
                if(best==null)break;
                Entry item=best.buffer.remove(0);
                String identity=item.identity();
                for(Cursor c:cursors){
                    if(c==best)continue;
                    while(!c.buffer.isEmpty()&&identity.equals(c.buffer.get(0).identity()))
                        item=item.merge(c.buffer.remove(0));
                }
                if(seen.add(identity))result.add(item);
            }
        }finally{pool.shutdownNow();}
        int failures=0;boolean more=false,searching=false;
        for(Cursor c:cursors){
            if(c.failed)failures++;
            if(c.deferred)searching=true;
            if(!c.ended||!c.buffer.isEmpty())more=true;
        }
        return new Batch(result,more,searching,failures);
    }
    private void fillHeads(ExecutorService pool,Progress progress,Cancel cancel)throws InterruptedException{
        List<Cursor> needed=new ArrayList<>();
        for(Cursor c:cursors)if(c.buffer.isEmpty()&&!c.ended&&!c.failed&&!c.deferred)needed.add(c);
        if(needed.isEmpty())return;
        AtomicInteger finished=new AtomicInteger();List<Future<?>> tasks=new ArrayList<>();
        for(Cursor cursor:needed)tasks.add(pool.submit(()->{
            try{fill(cursor,cancel);}
            catch(Exception error){cursor.failed=true;}
            finally{if(progress!=null)progress.update(finished.incrementAndGet(),needed.size());}
        }));
        for(Future<?> task:tasks){
            if(cancelled(cancel)){for(Future<?> t:tasks)t.cancel(true);return;}
            try{task.get();}catch(java.util.concurrent.ExecutionException ignored){}
        }
    }
    private void fill(Cursor c,Cancel cancel)throws Exception{
        // Search in small rounds so older years can show partial results and
        // progress instead of blocking the screen while every page loads.
        for(int scans=0;scans<5&&!cancelled(cancel);scans++){
            List<Entry> page=c.source.load(c.page);
            if(page==null)throw new IllegalStateException("Empty source response");
            if(page.isEmpty()){c.ended=true;return;}
            String signature=page.size()+"|"+page.get(0).identity()+"|"+page.get(page.size()-1).identity();
            if(signature.equals(c.lastPage))throw new IllegalStateException("Repeated source page");
            c.lastPage=signature;c.page++;
            for(Entry entry:page)if(entry!=null&&(year==0||yearOf(entry.date)==year)&&
                (filter==null||filter.accepts(entry)))c.buffer.add(entry);
            Collections.sort(c.buffer,NEWEST);
            if(!c.buffer.isEmpty())return;
        }
        if(!cancelled(cancel))c.deferred=true;
    }
    private static boolean cancelled(Cancel cancel){
        return Thread.currentThread().isInterrupted()||(cancel!=null&&cancel.cancelled());
    }
}
