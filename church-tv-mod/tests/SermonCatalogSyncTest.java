package com.church.recordmod;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public final class SermonCatalogSyncTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static MergedSermons.Entry item(String id,String date,int source){
        return new MergedSermons.Entry(id,"말씀 "+id,date,"",source==MergedSermons.LOGOS?"https://example.test/video":"",
            source==MergedSermons.YBS?"https://example.test/"+id:"",source,"예배");
    }
    private static final class Remote implements MergedSermons.BoundedSource {
        volatile List<List<MergedSermons.Entry>> pages;volatile boolean failSecond;volatile int bound;
        final AtomicInteger first=new AtomicInteger(),other=new AtomicInteger();
        Remote(List<List<MergedSermons.Entry>> pages){this.pages=pages;}
        public int lastPage(){return bound;}
        public void restoreLastPage(int n){bound=n;}
        public List<MergedSermons.Entry> load(int page)throws Exception{
            List<List<MergedSermons.Entry>> current=pages;
            if(page==1){first.incrementAndGet();bound=current.size();}else other.incrementAndGet();
            if(failSecond&&page>1)throw new IOException("network unavailable");
            return page<=current.size()?new ArrayList<>(current.get(page-1)):Collections.emptyList();
        }
    }
    public static void main(String[] args)throws Exception{
        File dir=Files.createTempDirectory("catalog-sync").toFile();File file=new File(dir,"index.bin");
        SermonCatalog catalog=new SermonCatalog(file);AtomicLong now=new AtomicLong(1_000_000);
        Remote logos=new Remote(Arrays.asList(Collections.singletonList(item("1","2020-01-01",MergedSermons.LOGOS)),
            Collections.singletonList(item("2","2010-01-01",MergedSermons.LOGOS))));
        Remote ybs=new Remote(Arrays.asList(Collections.singletonList(item("3","2024-01-01",MergedSermons.YBS)),
            Collections.singletonList(item("4","2005-01-01",MergedSermons.YBS))));
        SermonCatalogSync sync=new SermonCatalogSync(catalog,()->Arrays.asList(
            new SermonCatalogSync.Plan("logos",(MergedSermons.Source)logos),new SermonCatalogSync.Plan("ybs",ybs)),now::get);
        check(sync.syncNow(true),"initial synchronization succeeds");
        check(catalog.isComplete()&&catalog.snapshot("","",0).years.equals(Arrays.asList(2024,2020,2010,2005)),"initial sync indexes both archives");
        check(new SermonCatalog(file).snapshot("","",0).years.equals(Arrays.asList(2024,2020,2010,2005)),"full catalog is available after restart");
        logos.first.set(0);logos.other.set(0);ybs.first.set(0);ybs.other.set(0);
        ybs.pages=Arrays.asList(Collections.singletonList(item("5","2026-01-01",MergedSermons.YBS)),
            Collections.singletonList(item("4","2005-01-01",MergedSermons.YBS)));
        now.addAndGet(3600000);
        check(sync.syncNow(false),"incremental update succeeds");
        check(catalog.snapshot("","",0).years.equals(Arrays.asList(2026,2020,2010,2005)),"new years appear and removed years disappear");
        check(logos.first.get()==1&&logos.other.get()==0,"an unchanged source only checks its first page");
        check(ybs.first.get()>=1&&ybs.other.get()>=1,"a changed source is refreshed fully");
        ybs.pages=Arrays.asList(Collections.singletonList(item("6","2027-01-01",MergedSermons.YBS)),
            Collections.singletonList(item("4","2005-01-01",MergedSermons.YBS)));
        ybs.failSecond=true;now.addAndGet(3600000);
        check(!sync.syncNow(false),"an interrupted source refresh is reported");
        check(catalog.snapshot("","",0).years.containsAll(Arrays.asList(2027,2026,2005)),
            "a failed refresh keeps the earlier catalog as well as new results already seen");
        ybs.failSecond=false;check(sync.syncNow(false),"retry succeeds");
        check(catalog.snapshot("","",0).years.equals(Arrays.asList(2027,2020,2010,2005)),"retry updates the changed source without erasing other providers");
        File partialFile=new File(dir,"partial.bin");
        SermonCatalog partial=new SermonCatalog(partialFile);
        Remote interrupted=new Remote(Arrays.asList(Collections.singletonList(item("7","2022-01-01",MergedSermons.YBS)),
            Collections.singletonList(item("8","1998-01-01",MergedSermons.YBS))));
        interrupted.failSecond=true;
        SermonCatalogSync firstRun=new SermonCatalogSync(partial,()->Collections.singletonList(
            new SermonCatalogSync.Plan("ybs",interrupted)),now::get);
        check(!firstRun.syncNow(true)&&!partial.isComplete(),"an interrupted initial index remains incomplete");
        check(new SermonCatalog(partialFile).snapshot("","",0).years.equals(Collections.singletonList(2022)),
            "confirmed initial results survive a restart even before indexing completes");
        interrupted.failSecond=false;
        SermonCatalog restored=new SermonCatalog(partialFile);
        SermonCatalogSync resumed=new SermonCatalogSync(restored,()->Collections.singletonList(
            new SermonCatalogSync.Plan("ybs",interrupted)),now::get);
        check(resumed.syncNow(false)&&restored.isComplete(),"an incomplete catalog is rebuilt after restarting");
        check(restored.snapshot("","",0).years.equals(Arrays.asList(2022,1998)),
            "the resumed index includes confirmed old and new years");

        SermonCatalog live=new SermonCatalog(new File(dir,"live.bin"));
        CountDownLatch nextPageStarted=new CountDownLatch(1),allowNextPage=new CountDownLatch(1);
        MergedSermons.Source paced=page->{
            if(page==1)return Arrays.asList(item("91","2024-02-01",MergedSermons.LOGOS),item("92","2024-01-01",MergedSermons.LOGOS));
            if(page==2){
                nextPageStarted.countDown();
                if(!allowNextPage.await(8,TimeUnit.SECONDS))throw new IOException("Timed out waiting for next page");
                return Arrays.asList(item("93","2024-03-01",MergedSermons.LOGOS),item("94","2023-12-01",MergedSermons.LOGOS));
            }
            return Collections.emptyList();
        };
        SermonCatalogSync liveSync=new SermonCatalogSync(live,()->Collections.singletonList(new SermonCatalogSync.Plan("logos",paced)),now::get);
        AtomicBoolean synced=new AtomicBoolean();
        Thread syncThread=new Thread(()->synced.set(liveSync.syncNow(true)));
        syncThread.start();
        check(nextPageStarted.await(8,TimeUnit.SECONDS),"next page begins while the first results are available");
        List<MergedSermons.Entry> currentlyShown=live.snapshot("","",0).entries;
        check(currentlyShown.size()==2,"the first results can be viewed before indexing finishes");
        allowNextPage.countDown();syncThread.join(8000);
        check(!syncThread.isAlive()&&synced.get(),"indexing continues after the reader reaches the end");
        List<MergedSermons.Entry> scrollable=SermonResults.keepVisiblePrefix(currentlyShown,2,live.snapshot("","",0).entries);
        check(scrollable.size()==4&&scrollable.get(0).id.equals("91")&&scrollable.get(1).id.equals("92")&&
            scrollable.get(2).id.equals("93")&&scrollable.get(3).id.equals("94"),
            "later pages become scrollable without moving or duplicating the currently shown cards");
        System.out.println("SERMON_CATALOG_SYNC_PASS");
    }
}
