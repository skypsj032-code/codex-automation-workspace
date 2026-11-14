package com.church.recordmod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Background synchronization of the local worship metadata catalog. */
final class SermonCatalogSync {
    interface Factory {List<Plan> create()throws Exception;}
    interface Clock {long now();}
    static final class Plan {
        final String key;final MergedSermons.Source source;final MergedSermons.BoundedSource bounded;
        Plan(String key,MergedSermons.Source source){this.key=key;this.source=source;this.bounded=null;}
        Plan(String key,MergedSermons.BoundedSource source){this.key=key;this.source=source;this.bounded=source;}
    }
    private static final long HEAD_INTERVAL=60L*60*1000,FULL_INTERVAL=7L*24*60*60*1000,RETRY_INTERVAL=2L*60*1000;
    private final SermonCatalog catalog;private final Factory factory;private final Clock clock;
    private final ExecutorService coordinator=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"SermonCatalogSync");t.setDaemon(true);return t;});
    private volatile boolean running,scheduled,failed,storageError;
    private volatile int pagesChecked;private volatile long retryAfter;
    SermonCatalogSync(SermonCatalog catalog,Factory factory,Clock clock){this.catalog=catalog;this.factory=factory;this.clock=clock;}
    SermonCatalog catalog(){return catalog;}
    boolean isRunning(){return running||scheduled;}
    boolean hasFailed(){return failed;}
    boolean hasStorageError(){return storageError;}
    int pagesChecked(){return pagesChecked;}
    synchronized void startIfDue(){
        long now=clock.now();
        if(running||scheduled||now<retryAfter)return;
        if(catalog.isComplete()&&now>=catalog.lastFullAt()&&now-catalog.lastFullAt()<FULL_INTERVAL&&
            now>=catalog.lastHeadAt()&&now-catalog.lastHeadAt()<HEAD_INTERVAL)return;
        schedule();
    }
    synchronized void retry(){if(running||scheduled)return;retryAfter=0;schedule();}
    private void schedule(){scheduled=true;coordinator.execute(()->{try{syncNow(false);}finally{scheduled=false;}});}
    boolean syncNow(boolean forceFull){
        synchronized(this){if(running)return false;running=true;}
        boolean success=false;pagesChecked=0;failed=false;
        try{
            List<Plan> plans=factory.create();if(plans==null||plans.isEmpty())throw new IllegalStateException("No catalog sources");
            long now=clock.now();boolean full=forceFull||!catalog.isComplete()||now<catalog.lastFullAt()||now-catalog.lastFullAt()>=FULL_INTERVAL;
            if(full)success=scan(plans,true);
            else{
                HeadResult heads=checkHeads(plans);
                boolean scanned=heads.changed.isEmpty()||scan(heads.changed,false);
                success=heads.complete&&scanned;
                if(success){catalog.markHeadChecked(clock.now());save();}
            }
        }catch(Exception ignored){success=false;}
        finally{
            if(!success)save();
            failed=!success;retryAfter=success?0:clock.now()+RETRY_INTERVAL;running=false;
        }
        return success;
    }
    private static final class Head {
        final Plan plan;final List<MergedSermons.Entry> entries;
        Head(Plan plan,List<MergedSermons.Entry> entries){this.plan=plan;this.entries=entries;}
    }
    private static final class HeadResult {
        final List<Plan> changed=new ArrayList<>();boolean complete=true;
    }
    private HeadResult checkHeads(List<Plan> plans)throws InterruptedException{
        HeadResult result=new HeadResult();
        ExecutorService pool=Executors.newFixedThreadPool(Math.min(13,Math.max(1,plans.size())),r->{Thread t=new Thread(r,"SermonCatalogHeads");t.setDaemon(true);return t;});
        ExecutorCompletionService<Head> completed=new ExecutorCompletionService<>(pool);
        List<Future<Head>> futures=new ArrayList<>();
        try{
            for(Plan plan:plans)futures.add(completed.submit(()->{
                List<MergedSermons.Entry> entries=plan.source.load(1);
                if(entries==null)throw new IllegalStateException("Empty response");
                return new Head(plan,entries);
            }));
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(20);
            for(int i=0;i<plans.size();i++){
                long left=deadline-System.nanoTime();if(left<=0){result.complete=false;break;}
                Future<Head> future=completed.poll(left,TimeUnit.NANOSECONDS);
                if(future==null){result.complete=false;break;}
                try{
                    Head head=future.get();catalog.recordEntries(head.plan.key,head.entries);
                    if(!SermonCatalog.signature(head.entries).equals(catalog.headSignature(head.plan.key)))result.changed.add(head.plan);
                }catch(Exception error){result.complete=false;}
            }
        }finally{for(Future<?> future:futures)if(!future.isDone())future.cancel(true);pool.shutdownNow();}
        return result;
    }
    private boolean scan(List<Plan> plans,boolean full)throws Exception{
        SermonCatalog stage=new SermonCatalog(null);Set<String> keys=new HashSet<>();
        AtomicBoolean active=new AtomicBoolean(true);List<MergedSermons.Source> sources=new ArrayList<>();
        for(Plan plan:plans){
            if(plan.key==null||plan.key.isEmpty()||!keys.add(plan.key))throw new IllegalStateException("Invalid source");
            stage.ensureSource(plan.key);
            if(plan.bounded!=null){
                MergedSermons.BoundedSource source=new MergedSermons.BoundedSource(){
                    public int lastPage(){return plan.bounded.lastPage();}
                    public void restoreLastPage(int page){plan.bounded.restoreLastPage(page);}
                    public List<MergedSermons.Entry> load(int page)throws Exception{
                        List<MergedSermons.Entry> entries=plan.bounded.load(page);observe(active,stage,plan.key,page,entries);return entries;
                    }
                };
                sources.add(new ArchivePageOrder(source));
            }else sources.add(page->{
                List<MergedSermons.Entry> entries=plan.source.load(page);observe(active,stage,plan.key,page,entries);return entries;
            });
        }
        // Large metadata pages can take longer on mobile connections than the interactive search deadline.
        MergedSermons feed=new MergedSermons(sources,0,entry->entry.source!=0,true,30000);
        boolean success=false;long lastSave=System.nanoTime();
        try{
            while(!Thread.currentThread().isInterrupted()){
                MergedSermons.Batch batch=feed.next(200,null,()->Thread.currentThread().isInterrupted(),false);
                pagesChecked=batch.pagesChecked;
                if(System.nanoTime()-lastSave>TimeUnit.SECONDS.toNanos(2)){save();lastSave=System.nanoTime();}
                if(!batch.more){success=batch.failures==0;break;}
                if(!batch.autoMore)break;
                if(batch.entries.isEmpty())Thread.sleep(15);
            }
        }finally{active.set(false);feed.close();}
        if(success){catalog.replaceSources(stage,keys,clock.now(),full);save();}
        return success;
    }
    private void observe(AtomicBoolean active,SermonCatalog stage,String key,int page,List<MergedSermons.Entry> entries){
        if(entries==null)throw new IllegalStateException("Empty response");
        if(!active.get())return;
        stage.recordEntries(key,entries);catalog.recordEntries(key,entries);
        if(page==1)stage.recordHead(key,entries);
    }
    private void save(){storageError=!catalog.save();}
}
