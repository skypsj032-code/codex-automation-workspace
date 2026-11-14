package com.church.recordmod;

import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class SermonPageCacheTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static MergedSermons.Entry entry(String id){return new MergedSermons.Entry(id,"말씀 "+id,
        "2020-01-01","https://example.test/cover","https://example.test/video","",MergedSermons.LOGOS,"주일 예배");}
    public static void main(String[] args)throws Exception{
        File directory=Files.createTempDirectory("sermon-page-cache").toFile();
        AtomicLong now=new AtomicLong(1_000_000L);AtomicInteger network=new AtomicInteger(),version=new AtomicInteger(1);
        MergedSermons.Source server=page->{network.incrementAndGet();return Collections.singletonList(entry(page+"-v"+version.get()));};
        SermonPageCache cache=new SermonPageCache(directory,now::get);
        cache.load("logos:user-a",1,server);
        List<MergedSermons.Entry> first=cache.load("logos:user-a",2,server);
        check(first.size()==1&&network.get()==2,"first visit loads from source");
        SermonPageCache restarted=new SermonPageCache(directory,now::get);
        List<MergedSermons.Entry> cached=restarted.load("logos:user-a",2,server);
        check(network.get()==2&&cached.get(0).id.equals("2-v1")&&cached.get(0).category.equals("주일 예배"),
            "page data survives restart without another request");
        restarted.load("logos:user-b",2,server);
        check(network.get()==3,"different accounts are not mixed");
        now.addAndGet(6L*60*1000);version.incrementAndGet();
        restarted.load("logos:user-a",1,server);
        List<MergedSermons.Entry> shifted=restarted.load("logos:user-a",2,server);
        check(network.get()==5&&shifted.get(0).id.equals("2-v2"),
            "when page one changes, old later pages must be refreshed to avoid missing shifted videos");
        now.addAndGet(2L*60*60*1000);
        restarted.load("logos:user-a",2,server);
        check(network.get()==6,"expired pages refresh from source");
        AtomicInteger emptyCalls=new AtomicInteger();
        MergedSermons.Source empty=page->{emptyCalls.incrementAndGet();return Collections.emptyList();};
        restarted.load("ybs:empty",1,empty);restarted.load("ybs:empty",1,empty);
        check(emptyCalls.get()==2,"an empty response is not cached as a permanent end of list");
        CountDownLatch gate=new CountDownLatch(1);AtomicInteger concurrentCalls=new AtomicInteger();
        MergedSermons.Source slow=page->{concurrentCalls.incrementAndGet();gate.await();return Collections.singletonList(entry("88"));};
        cache.load("ybs:concurrent",1,page->Collections.singletonList(entry("anchor")));
        ExecutorService threads=Executors.newFixedThreadPool(2);
        try{
            Future<?> a=threads.submit(()->{try{cache.load("ybs:concurrent",3,slow);}catch(Exception e){throw new RuntimeException(e);}});
            Future<?> b=threads.submit(()->{try{restarted.load("ybs:concurrent",3,slow);}catch(Exception e){throw new RuntimeException(e);}});
            Thread.sleep(100);gate.countDown();a.get();b.get();
            check(concurrentCalls.get()==1,"overlapping loads reuse a single request");
        }finally{gate.countDown();threads.shutdownNow();}
        CountDownLatch firstStarted=new CountDownLatch(1),releaseStuck=new CountDownLatch(1);
        AtomicInteger retryCalls=new AtomicInteger();
        MergedSermons.Source stuck=page->{
            int call=retryCalls.incrementAndGet();
            if(call==1){firstStarted.countDown();releaseStuck.await();}
            return Collections.singletonList(entry("retry-"+call));
        };
        cache.load("ybs:stuck",1,page->Collections.singletonList(entry("anchor")));
        ExecutorService retryThreads=Executors.newFixedThreadPool(2);
        try{
            Future<?> firstAttempt=retryThreads.submit(()->{try{cache.load("ybs:stuck",2,stuck);}catch(Exception e){throw new RuntimeException(e);}});
            check(firstStarted.await(1,TimeUnit.SECONDS),"first request started");
            Future<List<MergedSermons.Entry>> retry=retryThreads.submit(()->restarted.load("ybs:stuck",2,stuck));
            check(retry.get(2500,TimeUnit.MILLISECONDS).get(0).id.equals("retry-2"),
                "a stuck request must not prevent a later retry");
            releaseStuck.countDown();firstAttempt.get(1,TimeUnit.SECONDS);
        }finally{releaseStuck.countDown();retryThreads.shutdownNow();}
        System.out.println("SERMON_PAGE_CACHE_PASS");
    }
}
