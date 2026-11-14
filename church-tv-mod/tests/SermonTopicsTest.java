package com.church.recordmod;

import java.util.Arrays;
import java.util.List;

public final class SermonTopicsTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static MergedSermons.Entry video(String id,String title,String date,String category,int source){
        return new MergedSermons.Entry(id,title,date,"",source==MergedSermons.LOGOS?"https://example.test/"+id:"",
            source==MergedSermons.YBS?"https://example.test/"+id:"",source,category);
    }
    public static void main(String[] args){
        List<String> labels=SermonTopics.labels();
        check(labels.containsAll(Arrays.asList("기도","믿음","회개","영적생활","가정","고난·부활")),
            "the topic picker uses the publisher's actual subject names");
        check(SermonTopics.matches("기도","쉬지 말고 기도하라"),"prayer titles appear under prayer");
        check(SermonTopics.matches("고난·부활","부활의 소망"),"both halves of the resurrection topic are searchable");
        check(SermonTopics.matches("가정","예수 안의 행복한 부부"),"related title words are searchable");
        check(!SermonTopics.matches("기도","포기 도전"),"keywords do not join unrelated words across spaces");
        check(!SermonTopics.matches("회개","성령 충만한 생활"),"unrelated titles are excluded");
        check(!SermonTopics.matches("알 수 없는 주제","기도하라"),"an unknown topic never shows everything");
        check(SermonTopics.matches("","어떤 말씀"),"the all-topics choice does not filter titles");
        check(SermonTopics.publisherUrl("기도").equals("https://www.yonseibooks.com/shop/list.php?ca_id=3025"),
            "the publisher link uses its actual prayer category");
        SermonCatalog catalog=new SermonCatalog(null);
        catalog.recordEntries("logos",Arrays.asList(
            video("1","기도의 능력","2024-01-01","",MergedSermons.LOGOS),
            video("2","성령 충만하라","2023-01-01","",MergedSermons.LOGOS),
            video("3","함께하시는 주님","2010-01-01","",MergedSermons.LOGOS)));
        catalog.recordEntries("ybs",Arrays.asList(
            video("3","믿음으로 기도하라","2010-01-01","금요철야예배",MergedSermons.YBS),
            video("4","회개와 기도","1998-01-01","금요철야예배",MergedSermons.YBS)));
        SermonCatalog.Snapshot prayer=catalog.snapshot("","",0,"기도");
        check(prayer.entries.size()==3&&prayer.years.equals(Arrays.asList(2024,2010,1998)),
            "topic results merge both providers and only expose matching years");
        SermonCatalog.Snapshot joined=catalog.snapshot("","금요철야예배",2010,"기도");
        check(joined.entries.size()==1,
            "topic, worship type and year can be combined even when titles differ across sources");
        check(joined.entries.get(0).title.equals("함께하시는 주님")&&joined.entries.get(0).alternateTitle.contains("기도")&&!joined.entries.get(0).streamUrl.isEmpty()&&
            joined.entries.get(0).source==(MergedSermons.LOGOS|MergedSermons.YBS),
            "the canonical title stays stable and the matching alternate title is preserved");
        check(catalog.snapshot("회개","금요철야예배",1998,"기도").entries.size()==1,
            "keyword search works together with a topic, worship type and year");
        check(catalog.snapshot("","",2023,"기도").entries.isEmpty(),"a different topic is not added to the selected year");
        check(catalog.snapshot("","",0,"알 수 없는 주제").entries.isEmpty(),"an invalid topic cannot leak other results");
        catalog.recordEntries("logos",Arrays.asList(video("5","기도로 구하라","2026-01-01","",MergedSermons.LOGOS)));
        check(catalog.snapshot("","",0,"기도").years.get(0)==2026,"newly indexed sermons appear in topic results");
        System.out.println("SERMON_TOPICS_PASS");
    }
}
