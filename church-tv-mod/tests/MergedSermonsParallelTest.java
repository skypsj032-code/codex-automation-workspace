package com.church.recordmod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class MergedSermonsParallelTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static MergedSermons.Entry item(String id,String date){
        return new MergedSermons.Entry(id,"말씀 "+id,date,"","https://example.test/video","",MergedSermons.YBS);
    }
    public static void main(String[] args)throws Exception{
        allSourcesStartTogether();multiplePagesOverlap();unsortedDatesAreNotDropped();mixedSiteSearchContinues();largeBatchStillShowsEarlyResults();
        System.out.println("MERGED_SERMONS_PARALLEL_PASS");
    }
    private static void allSourcesStartTogether()throws Exception{
        CountDownLatch started=new CountDownLatch(13),release=new CountDownLatch(1);
        List<MergedSermons.Source> sources=new ArrayList<>();
        for(int i=0;i<13;i++){final int n=i;sources.add(page->{
            if(page>1)return Collections.emptyList();started.countDown();release.await();
            return Collections.singletonList(item(""+(100+n),"2020-01-01"));
        });}
        MergedSermons feed=new MergedSermons(sources,2020);
        ExecutorService caller=Executors.newSingleThreadExecutor();
        try{
            Future<MergedSermons.Batch> f=caller.submit(()->feed.next(20,null,()->false));
            check(started.await(1200,TimeUnit.MILLISECONDS),"all 13 sources should start without waiting for other categories");
            release.countDown();f.get();
        }finally{release.countDown();feed.close();caller.shutdownNow();}
    }
    private static void multiplePagesOverlap()throws Exception{
        CountDownLatch started=new CountDownLatch(2),release=new CountDownLatch(1);
        MergedSermons.Source source=page->{
            if(page==1)return Collections.singletonList(item("1","2026-01-01"));
            if(page==2||page==3){started.countDown();release.await();
                return Collections.singletonList(item(""+page,page==3?"2020-01-01":"2025-01-01"));}
            return Collections.emptyList();
        };
        MergedSermons feed=new MergedSermons(Collections.singletonList(source),2020);
        ExecutorService caller=Executors.newSingleThreadExecutor();
        try{
            Future<MergedSermons.Batch> f=caller.submit(()->feed.next(20,null,()->false));
            check(started.await(1200,TimeUnit.MILLISECONDS),"older pages should be requested in parallel");
            release.countDown();boolean found=false;
            for(MergedSermons.Entry e:f.get().entries)if(e.id.equals("3"))found=true;
            for(int i=0;i<8&&!found;i++)for(MergedSermons.Entry e:feed.next(20,null,()->false).entries)
                if(e.id.equals("3"))found=true;
            check(found,"parallel search returns the target year");
        }finally{release.countDown();feed.close();caller.shutdownNow();}
    }
    private static void unsortedDatesAreNotDropped()throws Exception{
        String[] dates={"2026-01-01","2020-01-01","2017-01-01","2020-12-01"};
        MergedSermons.Source source=page->page<=dates.length?
            Collections.singletonList(item(""+page,dates[page-1])):Collections.emptyList();
        MergedSermons feed=new MergedSermons(Collections.singletonList(source),2020);
        try{
            java.util.Set<String> ids=new java.util.HashSet<>();boolean finished=false;
            for(int i=0;i<20;i++){
                MergedSermons.Batch batch=feed.next(20,null,()->false);
                for(MergedSermons.Entry e:batch.entries)ids.add(e.id);
                if(!batch.more){finished=true;break;}
            }
            check(finished&&ids.contains("2")&&ids.contains("4"),"dates out of order must not hide matching sermons");
        }finally{feed.close();}
    }
    private static void mixedSiteSearchContinues()throws Exception{
        MergedSermons.Source mixed=page->{
            if(page==1)return Collections.singletonList(new MergedSermons.Entry("501","찬양 결과","2020-01-01","","","https://example.test/page",0));
            if(page==2)return Collections.singletonList(item("502","2020-01-02"));
            return Collections.emptyList();
        };
        MergedSermons feed=new MergedSermons(Collections.singletonList(mixed),2020,e->e.source!=0,true);
        try{
            boolean found=false;
            for(int i=0;i<10&&!found;i++)for(MergedSermons.Entry e:feed.next(20,null,()->false).entries)
                if(e.id.equals("502"))found=true;
            check(found,"non-worship results on one site-search page must not hide later worship results");
        }finally{feed.close();}
    }
    private static void largeBatchStillShowsEarlyResults()throws Exception{
        CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        MergedSermons.Source fast=page->{
            if(page>1)return Collections.emptyList();
            List<MergedSermons.Entry> entries=new ArrayList<>();
            for(int i=0;i<150;i++)entries.add(item(""+(1000+i),"2020-01-01"));
            return entries;
        };
        MergedSermons.Source slow=page->{
            if(page>1)return Collections.emptyList();
            started.countDown();release.await();return Collections.singletonList(item("9999","2020-02-01"));
        };
        MergedSermons feed=new MergedSermons(java.util.Arrays.asList(fast,slow),2020);
        ExecutorService caller=Executors.newSingleThreadExecutor();
        try{
            Future<MergedSermons.Batch> first=caller.submit(()->feed.next(100,null,()->false));
            check(started.await(1,TimeUnit.SECONDS),"slow source started");
            MergedSermons.Batch initial=first.get(1500,TimeUnit.MILLISECONDS);
            check(!initial.entries.isEmpty()&&initial.initialPending,"larger batches still show results without waiting for slow sources");
            java.util.Set<String> ids=new java.util.HashSet<>();
            for(MergedSermons.Entry e:initial.entries)ids.add(e.id);
            release.countDown();boolean done=false;
            for(int i=0;i<12;i++){
                MergedSermons.Batch batch=feed.next(100,null,()->false);
                for(MergedSermons.Entry e:batch.entries)ids.add(e.id);
                if(!batch.more){done=true;break;}
            }
            check(done&&ids.size()==151&&ids.contains("9999"),"large batches keep every source and result");
        }finally{release.countDown();feed.close();caller.shutdownNow();}
    }
}
