package com.church.recordmod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public final class ArchivePageOrderTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static final class Source implements MergedSermons.BoundedSource {
        final List<Integer> calls=Collections.synchronizedList(new ArrayList<>());final int bound;volatile int discovered;
        Source(int bound){this.bound=bound;}
        public int lastPage(){return discovered;}
        public void restoreLastPage(int value){discovered=value;}
        public List<MergedSermons.Entry> load(int page){
            calls.add(page);if(page==1)discovered=bound;
            if(page>5)return Collections.emptyList();
            String date=(page==2||page==4)?"1998-01-01":page==5?"2002-01-01":"2024-01-01";
            return Collections.singletonList(new MergedSermons.Entry(""+page,"말씀 "+page,date,"","","https://example.test/"+page,MergedSermons.YBS));
        }
    }
    public static void main(String[] args)throws Exception{
        Source bounded=new Source(5);ArchivePageOrder reversed=new ArchivePageOrder(bounded);
        check(reversed.load(1).size()==1&&!reversed.oldestChecked(),"the first page alone does not prove the oldest page was checked");
        check(reversed.load(2).size()==1&&reversed.oldestChecked(),"the actual oldest page is marked checked");
        for(int page=3;page<=5;page++)check(reversed.load(page).size()==1,"page remains accessible");
        check(reversed.load(6).isEmpty(),"stop at the known archive end");
        check(bounded.calls.equals(Arrays.asList(1,5,4,3,2)),"check the oldest pages before newer pages");
        Source unknown=new Source(0);ArchivePageOrder fallback=new ArchivePageOrder(unknown);
        for(int page=1;page<=3;page++)fallback.load(page);
        check(unknown.calls.equals(Arrays.asList(1,2,3)),"unknown bounds fall back to complete forward scanning");
        Source one=new Source(1);ArchivePageOrder single=new ArchivePageOrder(one);
        single.load(1);check(single.oldestChecked()&&single.load(2).isEmpty()&&one.calls.equals(Arrays.asList(1)),"one-page archive ends correctly");
        Source mixed=new Source(5);MergedSermons feed=new MergedSermons(Collections.singletonList(new ArchivePageOrder(mixed)),1998);
        try{
            Set<String> ids=new HashSet<>();boolean done=false;int checked=0,oldest=0,total=0;
            for(int i=0;i<20;i++){
                MergedSermons.Batch batch=feed.next(20,null,()->false);
                check(batch.pagesChecked>=checked,"page progress never moves backwards");checked=batch.pagesChecked;
                oldest=batch.archivesChecked;total=batch.archivesTotal;
                for(MergedSermons.Entry entry:batch.entries)ids.add(entry.id);
                if(!batch.more){done=true;break;}
            }
            check(done&&ids.equals(new HashSet<>(Arrays.asList("2","4"))),"out-of-order dates are all included");
            check(checked==5,"progress reports every confirmed page, including pages without matches");
            check(oldest==1&&total==1,"progress distinguishes an actual oldest-page check from an unchecked archive");
        }finally{feed.close();}
        Source no1990=new Source(5);MergedSermons emptyFeed=new MergedSermons(Collections.singletonList(new ArchivePageOrder(no1990)),1990);
        try{
            boolean done=false;int checked=0;
            for(int i=0;i<20;i++){
                MergedSermons.Batch batch=emptyFeed.next(20,null,()->false);checked=batch.pagesChecked;
                check(batch.entries.isEmpty(),"unmatched years must not return another year's sermons");
                if(!batch.more){done=true;break;}
            }
            check(done&&checked==5,"a year with no videos finishes after checking the full archive");
        }finally{emptyFeed.close();}
        staleLastPageIsRetryable();
        oldPagesOverlap();
        System.out.println("ARCHIVE_PAGE_ORDER_PASS");
    }
    private static void staleLastPageIsRetryable()throws Exception{
        MergedSermons.BoundedSource source=new MergedSermons.BoundedSource(){
            private volatile int last;
            public int lastPage(){return last;}
            public void restoreLastPage(int page){last=page;}
            public List<MergedSermons.Entry> load(int page){
                if(page==1)last=10;
                if(page>=10)return Collections.emptyList();
                String date=page==1?"2025-01-01":"1998-01-01";
                return Collections.singletonList(new MergedSermons.Entry(""+page,"말씀 "+page,date,"","","https://example.test/"+page,MergedSermons.YBS));
            }
        };
        MergedSermons feed=new MergedSermons(Collections.singletonList(new ArchivePageOrder(source)),1998);
        try{
            boolean failed=false;Set<String> found=new HashSet<>();
            for(int i=0;i<12&&!failed;i++){
                MergedSermons.Batch batch=feed.next(100,null,()->false,false);
                for(MergedSermons.Entry entry:batch.entries)found.add(entry.id);
                failed=batch.failures>0&&batch.more;
            }
            check(failed,"an unexpectedly empty last page must be retryable instead of reporting no results");
            boolean done=false;
            for(int i=0;i<30;i++){
                MergedSermons.Batch batch=feed.next(100,null,()->false,true);
                for(MergedSermons.Entry entry:batch.entries)found.add(entry.id);
                if(!batch.more){done=true;break;}
            }
            check(done&&found.equals(new HashSet<>(Arrays.asList("2","3","4","5","6","7","8","9"))),
                "retry falls back to a complete forward scan without reusing stale reverse pages");
        }finally{feed.close();}
    }
    private static void oldPagesOverlap()throws Exception{
        CountDownLatch started=new CountDownLatch(4),release=new CountDownLatch(1);
        MergedSermons.BoundedSource remote=new MergedSermons.BoundedSource(){
            public int lastPage(){return 10;}
            public void restoreLastPage(int page){}
            public List<MergedSermons.Entry> load(int page)throws Exception{
                if(page==1)return Collections.singletonList(new MergedSermons.Entry("1","최근","2025-01-01","","","https://example.test/1",MergedSermons.YBS));
                started.countDown();release.await();
                return Collections.singletonList(new MergedSermons.Entry(""+page,"예전","1998-01-01","","","https://example.test/"+page,MergedSermons.YBS));
            }
        };
        MergedSermons feed=new MergedSermons(Collections.singletonList(new ArchivePageOrder(remote)),1998);
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            Future<MergedSermons.Batch> response=worker.submit(()->feed.next(20,null,()->false));
            check(started.await(1200,TimeUnit.MILLISECONDS),"four old pages should be requested concurrently");
            release.countDown();check(!response.get(1500,TimeUnit.MILLISECONDS).entries.isEmpty(),"old results are returned promptly");
        }finally{release.countDown();feed.close();worker.shutdownNow();}
    }
}
