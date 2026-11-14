package com.church.recordmod;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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
        SermonResults duplicates=new SermonResults();
        duplicates.add(new MergedSermons.Entry("55","같은 말씀","2020-12-01","","","https://example.test/55",MergedSermons.YBS,"금요철야예배"));
        duplicates.add(new MergedSermons.Entry("55","같은 말씀","2020-12-01","","https://example.test/video","",MergedSermons.LOGOS));
        check(duplicates.size()==1,"a later copy of a sermon must update the card, not duplicate it");
        check(duplicates.get(0).source==(MergedSermons.LOGOS|MergedSermons.YBS)&&!duplicates.get(0).streamUrl.isEmpty(),
            "later native playback details and both sources are preserved");
        SermonResults ties=new SermonResults();
        ties.add(item("100","첫째","2020-01-01","",MergedSermons.YBS));
        ties.add(item("101","둘째","2020-01-01","",MergedSermons.YBS));
        ties.add(item("102","셋째","2020-01-01","",MergedSermons.LOGOS));
        SermonResults.Change updated=ties.upsert(item("101","둘째","2020-01-01","",MergedSermons.LOGOS));
        check(updated.oldIndex==2&&updated.index==1&&ties.get(0).id.equals("102")&&
            ties.get(1).id.equals("101")&&ties.get(2).id.equals("100"),
            "a merged video moves ahead of website-only results while equal-priority items retain their order");
        check(!ties.upsert(item("101","둘째","2020-01-01","",MergedSermons.LOGOS)).changed,
            "an unchanged duplicate should not rebuild its card");
        MergedSermons.Source nativeFeed=page->page==1?
            Collections.singletonList(item("31","말씀 새해","2020-01-01","",MergedSermons.LOGOS)):
            Collections.emptyList();
        MergedSermons.Source website=page->page<=5?
            Collections.singletonList(item(""+(100+page),"최근 말씀","2026-01-01","금요철야예배",MergedSermons.YBS)):
            page==6?Collections.singletonList(item("40","말씀 성탄","2020-12-01","금요철야예배",MergedSermons.YBS)):
            Collections.emptyList();
        MergedSermons feed=new MergedSermons(Arrays.asList(nativeFeed,website),2020,
            entry->SermonResults.matches(entry,"말씀",""));
        SermonResults combined=new SermonResults();
        for(int round=0;round<12&&combined.size()<2;round++){
            MergedSermons.Batch batch=feed.next(20,null,()->false);
            for(MergedSermons.Entry entry:batch.entries)combined.add(entry);
        }
        check(combined.size()==2,"both sources are searched across incremental batches");
        check(combined.get(0).id.equals("40")&&combined.get(1).id.equals("31"),"later website results sort before earlier native results");

        SermonCatalog catalog=new SermonCatalog(null);
        MergedSermons.Entry shownOne=item("501","말씀 하나","2024-02-01","",MergedSermons.LOGOS);
        MergedSermons.Entry shownTwo=item("502","말씀 둘","2024-01-01","",MergedSermons.LOGOS);
        MergedSermons.Entry newer=item("503","나중에 찾은 말씀","2024-03-01","",MergedSermons.YBS);
        MergedSermons.Entry older=item("504","오래된 말씀","2023-12-01","",MergedSermons.YBS);
        catalog.recordEntries("logos",Arrays.asList(shownOne,shownTwo));
        List<MergedSermons.Entry> shown=catalog.snapshot("","",0).entries;
        catalog.recordEntries("ybs",Arrays.asList(newer,older));
        List<MergedSermons.Entry> continued=SermonResults.keepVisiblePrefix(shown,2,catalog.snapshot("","",0).entries);
        check(continued.size()==4,"newly indexed videos remain available for scrolling without a refresh tap");
        check(continued.get(0).id.equals("501")&&continued.get(1).id.equals("502"),
            "new results must not move cards the reader is already looking at");
        check(continued.get(2).id.equals("503")&&continued.get(3).id.equals("504"),
            "newly indexed videos follow the visible cards in their latest sorted order");
        catalog.recordEntries("ybs",Collections.singletonList(item("505","더 오래된 말씀","2023-11-01","",MergedSermons.YBS)));
        List<MergedSermons.Entry> again=SermonResults.keepVisiblePrefix(continued,3,catalog.snapshot("","",0).entries);
        check(again.size()==5&&again.get(2).id.equals("503")&&again.get(3).id.equals("504")&&again.get(4).id.equals("505"),
            "repeated index updates append new results without duplicate cards");
        System.out.println("SERMON_RESULTS_PASS");
    }
}
