package com.church.recordmod;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;

public final class SermonTopicPraiseTest {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static MergedSermons.Entry logos(String id,String title,String date){
        return new MergedSermons.Entry(id,title,date,"","https://example.test/stream/"+id,"",MergedSermons.LOGOS);
    }
    private static MergedSermons.Entry ybs(String id,String title,String date,String category,String code){
        return new MergedSermons.Entry(id,title,date,"","","https://www.ybstv.com/page/subp.html?cd="+code+"&mo=_view&seq="+id,
            MergedSermons.YBS,category);
    }
    public static void main(String[] args)throws Exception{
        File file=new File(Files.createTempDirectory("topic-praise").toFile(),"catalog.bin");
        SermonCatalog catalog=new SermonCatalog(file);
        catalog.recordEntries("logos",Arrays.asList(
            logos("1","[주5 예배] 주 예수 나의 산 소망, 죽도록 사랑해야 해","2026-01-01"),
            logos("2","[찬양] 예수의 은혜","2025-01-01"),
            logos("3","예수로 찬양하는 삶","2024-01-01"),
            logos("4","예수만이 살길이다","2023-01-01"),
            logos("5","예수의 사랑","2022-01-01"),
            logos("8","[주2 예배찬양] 주 예수 나의 산 소망","2020-01-01")));
        catalog.recordEntries("ybs:BS111",Arrays.asList(
            ybs("1","[주5 예배] 주 예수 나의 산 소망, 죽도록 사랑해야 해","2026-01-01","주일 5부 감사찬양기도","BS111"),
            ybs("5","예수의 사랑","2022-01-01","주일 5부 감사찬양기도","BS111")));
        catalog.recordEntries("ybs:BS106",Collections.singletonList(
            ybs("6","예수님 말씀을 따라","2021-01-01","금요철야예배","BS106")));
        SermonCatalog.Snapshot topics=catalog.snapshot("","",0,"예수",Collections.singleton("예수의 사랑"));
        check(topics.entries.size()==3,"topic results exclude songs even when another source or publisher title matches");
        check(topics.entries.get(0).id.equals("3")&&topics.entries.get(1).id.equals("4")&&topics.entries.get(2).id.equals("6"),
            "sermons including the word praise are still shown");
        check(topics.years.equals(Arrays.asList(2024,2023,2021)),"song-only years are excluded from topic filters");
        check(catalog.snapshot("","",0).entries.size()==7,"all worship still includes the praise videos");
        check(catalog.save(),"catalog can be saved");
        SermonCatalog restored=new SermonCatalog(file);
        check(restored.snapshot("","",0,"예수",Collections.singleton("예수의 사랑")).entries.size()==3,
            "previously indexed songs are also filtered after restart");
        SermonCatalog partial=new SermonCatalog(null);
        partial.recordEntries("logos",Collections.singletonList(logos("7","[주5 예배] 주 예수 나의 산 소망","2020-01-01")));
        check(partial.snapshot("","",0,"예수").entries.isEmpty(),"known praise titles are hidden before YBS index finishes");
        System.out.println("SERMON_TOPIC_PRAISE_PASS");
    }
}
