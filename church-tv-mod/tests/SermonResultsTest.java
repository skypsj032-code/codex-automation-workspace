package com.church.recordmod;

import java.util.Arrays;
import java.util.Collections;

public final class SermonResultsTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static MergedSermons.Entry item(String id,String title,String date,String category,int source){
        return new MergedSermons.Entry(id,title,date,"","https://example.test/video","",source,category);
    }
    public static void main(String[] args)throws Exception{
        SermonResults results=new SermonResults();
        results.add(item("1","첫 말씀","2020-01-01","주일 2부 예배",MergedSermons.LOGOS));
        results.add(item("2","나중에 찾은 말씀","2020-12-01","금요철야예배",MergedSermons.YBS));
        results.add(item("3","가운데 말씀","2020-06-01","삼일예배",MergedSermons.YBS));
        check(results.get(0).id.equals("2")&&results.get(1).id.equals("3")&&results.get(2).id.equals("1"),
            "later batches must be inserted in newest-first order");
        check(SermonResults.matches(results.get(0),"나중에", ""),"keyword matches title");
        check(!SermonResults.matches(results.get(0),"없는 단어", ""),"keyword rejects unrelated title");
        check(SermonResults.matches(results.get(0),"", "금요철야예배"),"category matches YBSTV metadata");
        check(SermonResults.matches(item("4","주일 2부 예배 말씀","2020-01-01","",MergedSermons.LOGOS),"", "주일 2부 예배"),
            "native results use the title when category metadata is absent");
        check(!SermonResults.matches(results.get(2),"", "금요철야예배"),"other categories are excluded");
        MergedSermons.Source nativeFeed=page->page==1?
            Collections.singletonList(item("31","말씀 새해","2020-01-01","",MergedSermons.LOGOS)):
            Collections.emptyList();
        MergedSermons.Source website=page->page<=5?
            Collections.singletonList(item(""+(100+page),"최근 말씀","2026-01-01","금요철야예배",MergedSermons.YBS)):
            page==6?Collections.singletonList(item("40","말씀 성탄","2020-12-01","금요철야예배",MergedSermons.YBS)):
            Collections.emptyList();
        MergedSermons feed=new MergedSermons(Arrays.asList(nativeFeed,website),2020,
            entry->SermonResults.matches(entry,"말씀",""));
        MergedSermons.Batch first=feed.next(20,null,()->false),later=feed.next(20,null,()->false);
        check(first.searching&&first.entries.size()==1&&later.entries.size()==1,"both sources are searched across batches");
        SermonResults combined=new SermonResults();
        for(MergedSermons.Entry entry:first.entries)combined.add(entry);
        for(MergedSermons.Entry entry:later.entries)combined.add(entry);
        check(combined.get(0).id.equals("40")&&combined.get(1).id.equals("31"),"later website results sort before earlier native results");
        System.out.println("SERMON_RESULTS_PASS");
    }
}
