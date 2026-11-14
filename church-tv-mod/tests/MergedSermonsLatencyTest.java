package com.church.recordmod;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class MergedSermonsLatencyTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static MergedSermons.Entry item(String id,String date,int source){
        return new MergedSermons.Entry(id,"말씀 "+id,date,"",
            source==MergedSermons.LOGOS?"https://example.test/video":"",
            source==MergedSermons.YBS?"https://example.test/page":"",source);
    }
    public static void main(String[] args)throws Exception{
        CountDownLatch slowStarted=new CountDownLatch(1),releaseSlow=new CountDownLatch(1);
        MergedSermons.Source fast=page->page==1?
            Collections.singletonList(item("1","2026-01-01",MergedSermons.LOGOS)):Collections.emptyList();
        MergedSermons.Source slow=page->{
            if(page>1)return Collections.emptyList();
            slowStarted.countDown();releaseSlow.await();
            return Collections.singletonList(item("2","2026-02-01",MergedSermons.YBS));
        };
        MergedSermons feed=new MergedSermons(Arrays.asList(fast,slow),0);
        ExecutorService caller=Executors.newSingleThreadExecutor();
        try{
            Future<MergedSermons.Batch> response=caller.submit(()->feed.next(20,null,()->false));
            check(slowStarted.await(1,TimeUnit.SECONDS),"slow source started");
            MergedSermons.Batch first=response.get(1500,TimeUnit.MILLISECONDS);
            check(first.entries.size()==1&&first.entries.get(0).id.equals("1"),
                "fast result must appear while another source is blocked");
            check(first.more&&first.searching,"slow source should keep loading in the background");
            releaseSlow.countDown();
            boolean found=false;
            for(int i=0;i<8&&!found;i++)for(MergedSermons.Entry entry:feed.next(20,null,()->false).entries)
                if("2".equals(entry.id))found=true;
            check(found,"slow source result must be delivered later");
        }finally{releaseSlow.countDown();caller.shutdownNow();feed.close();}
        boundedFastSource();
        lateDuplicate();
        cancelPending();
        historySearch();
        timeoutAndRetry();
        retainHistoryAfterFailure();
        keepHealthySourcesAfterFailure();
        completedSourceDoesNotExpire();
        manySourcePagination();
        System.out.println("MERGED_SERMONS_LATENCY_PASS");
    }
    private static void boundedFastSource()throws Exception{
        CountDownLatch slowStarted=new CountDownLatch(1),release=new CountDownLatch(1);
        MergedSermons.Source fast=page->{
            if(page>1)return Collections.emptyList();
            java.util.List<MergedSermons.Entry> items=new ArrayList<>();
            for(int i=1;i<=12;i++)items.add(item(""+i,"2026-01-01",MergedSermons.LOGOS));
            return items;
        };
        MergedSermons.Source slow=page->{slowStarted.countDown();release.await();return Collections.singletonList(item("99","2026-02-01",MergedSermons.YBS));};
        MergedSermons feed=new MergedSermons(Arrays.asList(fast,slow),0);
        try{
            MergedSermons.Batch first=feed.next(20,null,()->false);
            check(slowStarted.await(1,TimeUnit.SECONDS),"blocked source started");
            check(first.entries.size()==4&&first.initialPending,"one fast source does not flood the list while another is starting");
            MergedSermons.Batch waiting=feed.next(20,null,()->false);
            check(waiting.entries.isEmpty()&&waiting.initialPending&&waiting.searching,"waiting does not keep consuming the fast source");
            release.countDown();
            boolean found=false;
            for(int i=0;i<8&&!found;i++)for(MergedSermons.Entry e:feed.next(20,null,()->false).entries)if("99".equals(e.id))found=true;
            check(found,"later source is not starved by a fast source");
        }finally{release.countDown();feed.close();}
    }
    private static void lateDuplicate()throws Exception{
        CountDownLatch release=new CountDownLatch(1);
        MergedSermons.Source first=page->page==1?
            Collections.singletonList(item("55","2026-01-01",MergedSermons.YBS)):Collections.emptyList();
        MergedSermons.Source later=page->{if(page>1)return Collections.emptyList();release.await();
            return Collections.singletonList(item("55","2026-01-01",MergedSermons.LOGOS));};
        MergedSermons feed=new MergedSermons(Arrays.asList(first,later),0);
        try{
            MergedSermons.Batch initial=feed.next(20,null,()->false);
            check(initial.entries.size()==1&&initial.entries.get(0).source==MergedSermons.YBS,"first source appears immediately");
            release.countDown();boolean upgraded=false;
            for(int i=0;i<8&&!upgraded;i++)for(MergedSermons.Entry e:feed.next(20,null,()->false).entries)
                if(e.id.equals("55")&&e.source==(MergedSermons.LOGOS|MergedSermons.YBS)&&!e.streamUrl.isEmpty())upgraded=true;
            check(upgraded,"later matching source updates the already visible item");
        }finally{release.countDown();feed.close();}
    }
    private static void cancelPending()throws Exception{
        CountDownLatch started=new CountDownLatch(1),stopped=new CountDownLatch(1);
        MergedSermons.Source blocked=page->{started.countDown();try{new CountDownLatch(1).await();}
            catch(InterruptedException expected){stopped.countDown();throw expected;}return Collections.emptyList();};
        MergedSermons feed=new MergedSermons(Collections.singletonList(blocked),0);
        MergedSermons.Batch waiting=feed.next(20,null,()->false);
        check(started.await(1,TimeUnit.SECONDS)&&waiting.searching&&waiting.more,"pending search is not an empty result");
        feed.close();check(stopped.await(1,TimeUnit.SECONDS),"leaving search cancels waiting source tasks");
    }
    private static void historySearch()throws Exception{
        MergedSermons.Source history=page->page<=3?
            Collections.singletonList(item(""+page,page==3?"2020-03-01":"2026-01-01",MergedSermons.YBS)):
            Collections.emptyList();
        MergedSermons feed=new MergedSermons(Collections.singletonList(history),2020);
        try{
            MergedSermons.Batch batch=feed.next(20,null,()->false);
            check(batch.entries.size()==1&&batch.entries.get(0).id.equals("3"),
                "older-year search should advance several pages in the same background request");
        }finally{feed.close();}
    }
    private static void timeoutAndRetry()throws Exception{
        CountDownLatch release=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        MergedSermons.Source source=page->{
            if(page>1)return Collections.emptyList();
            if(calls.incrementAndGet()==1){
                while(release.getCount()>0)try{release.await();}catch(InterruptedException ignored){}
                return Collections.singletonList(item("stale","2026-01-01",MergedSermons.YBS));
            }
            return Collections.singletonList(item("42","2026-02-01",MergedSermons.YBS));
        };
        MergedSermons feed=new MergedSermons(Collections.singletonList(source),0,null,false,150);
        try{
            MergedSermons.Batch timeout=feed.next(20,null,()->false);
            check(timeout.failures==1&&timeout.more,"an unresponsive source must become retryable promptly");
            boolean found=false;
            for(int i=0;i<5&&!found;i++)for(MergedSermons.Entry e:feed.next(20,null,()->false).entries)
                if(e.id.equals("42"))found=true;
            check(found,"a retry may finish without waiting for an unresponsive old request");
            release.countDown();
            MergedSermons.Batch last=feed.next(20,null,()->false);
            for(MergedSermons.Entry e:last.entries)check(!e.id.equals("stale"),"late timed-out response is ignored");
        }finally{release.countDown();feed.close();}
    }
    private static void retainHistoryAfterFailure()throws Exception{
        java.util.concurrent.atomic.AtomicInteger firstPage=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicBoolean fail=new java.util.concurrent.atomic.AtomicBoolean(true);
        MergedSermons.Source history=page->{
            if(page==1){firstPage.incrementAndGet();return Collections.singletonList(item("11","2026-01-01",MergedSermons.YBS));}
            if(page==2&&fail.getAndSet(false))throw new java.io.IOException("temporary interruption");
            if(page==2)return Collections.singletonList(item("12","2020-01-01",MergedSermons.YBS));
            return Collections.emptyList();
        };
        MergedSermons feed=new MergedSermons(Collections.singletonList(history),2020);
        try{
            MergedSermons.Batch failed=feed.next(20,null,()->false);
            check(failed.failures==1,"connection error is shown as retryable");
            boolean found=false;
            for(int i=0;i<5&&!found;i++)for(MergedSermons.Entry e:feed.next(20,null,()->false).entries)if(e.id.equals("12"))found=true;
            check(found&&firstPage.get()==1,"retry continues after previously scanned pages");
        }finally{feed.close();}
    }
    private static void keepHealthySourcesAfterFailure()throws Exception{
        CountDownLatch release=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger badCalls=new java.util.concurrent.atomic.AtomicInteger();
        MergedSermons.Source failed=page->{badCalls.incrementAndGet();throw new java.io.IOException("offline");};
        MergedSermons.Source slow=page->{if(page>1)return Collections.emptyList();release.await();
            return Collections.singletonList(item("66","2026-01-01",MergedSermons.YBS));};
        MergedSermons feed=new MergedSermons(Arrays.asList(failed,slow),0);
        try{
            MergedSermons.Batch partial=feed.next(20,null,()->false);
            check(partial.failures==1&&partial.initialPending,"a failed source must not hide another pending source");
            release.countDown();boolean found=false;
            for(int i=0;i<4&&!found;i++)for(MergedSermons.Entry e:feed.next(20,null,()->false,false).entries)
                if(e.id.equals("66"))found=true;
            check(found&&badCalls.get()==1,"automatic polling must not repeatedly retry a failed server");
        }finally{release.countDown();feed.close();}
    }
    private static void completedSourceDoesNotExpire()throws Exception{
        CountDownLatch release=new CountDownLatch(1);
        MergedSermons.Source fast=page->page==1?Collections.singletonList(item("70","2026-01-01",MergedSermons.LOGOS)):Collections.emptyList();
        MergedSermons.Source later=page->{if(page>1)return Collections.emptyList();release.await();
            return Collections.singletonList(item("71","2026-02-01",MergedSermons.YBS));};
        MergedSermons feed=new MergedSermons(Arrays.asList(fast,later),0,null,false,150);
        try{
            MergedSermons.Batch first=feed.next(1,null,()->false);
            check(first.entries.size()==1,"one source is visible");
            release.countDown();Thread.sleep(250);
            boolean found=false;MergedSermons.Batch next=feed.next(10,null,()->false);
            for(MergedSermons.Entry e:next.entries)if(e.id.equals("71"))found=true;
            check(found&&next.failures==0,"a finished source does not expire just because its result was read later");
        }finally{release.countDown();feed.close();}
    }
    private static void manySourcePagination()throws Exception{
        java.util.List<MergedSermons.Source> sources=new ArrayList<>();
        for(int i=0;i<13;i++){
            final int source=i;
            sources.add(page->page<=2?Collections.singletonList(
                item(""+(100+source*10+page),page==1?"2026-02-01":"2026-01-01",MergedSermons.YBS)):
                Collections.emptyList());
        }
        MergedSermons feed=new MergedSermons(sources,0);
        java.util.Set<String> found=new java.util.HashSet<>();boolean finished=false;
        try{
            for(int round=0;round<100;round++){
                MergedSermons.Batch batch=feed.next(3,null,()->false);
                check(batch.failures==0,"healthy sources should not fail");
                for(MergedSermons.Entry entry:batch.entries)found.add(entry.id);
                if(!batch.more){finished=true;break;}
            }
            check(finished&&found.size()==26,"incremental pages from all sources must remain available");
        }finally{feed.close();}
    }
}
