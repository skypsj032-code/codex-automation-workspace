package com.church.recordmod;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

public final class SermonPublisherTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static MergedSermons.Entry video(String id,String title,String date){
        return new MergedSermons.Entry(id,title,date,"","https://example.test/"+id,"",MergedSermons.LOGOS);
    }
    public static void main(String[] args){
        String page="<a href='?ca_id=3055&amp;page=99'>navigation outside pagination</a>"+
            "<span class='item-name-text'><a href='./item.php?it_id=1'><b>생각의 결과가 복 되게 하라</b></a></span>"+
            "<span class='item-name-text'><a href='./item.php?it_id=2'><b>믿음 &amp; 은혜</b></a></span>";
        List<String> titles=SermonPublisher.parseTitles(page);
        check(titles.equals(Arrays.asList("생각의 결과가 복 되게 하라","믿음 & 은혜")),
            "publisher product titles are read without pulling navigation links into the subject");
        check(SermonPublisher.sameTitle("생각의 결과가 복 되게 하라","[주일예배] 생각의 결과가 복 되게 하라 [연세중앙교회 윤석전 목사]"),
            "publisher title and video title match despite known broadcaster decorations");
        check(!SermonPublisher.sameTitle("기도하라","기도하라 그리고 믿으라"),"a longer different title is not presented as an exact match");
        check(!SermonTopics.matches("기도","경기도 성회"),"a location containing the prayer letters is not a prayer recommendation");
        check(SermonTopics.matches("기도","금요기도회"),"common compound prayer titles remain searchable");
        SermonCatalog catalog=new SermonCatalog(null);
        catalog.recordEntries("logos",Arrays.asList(video("1","생각의 결과가 복 되게 하라","2018-01-01"),
            video("2","영적생활을 회복하라","2017-01-01"),video("3","전혀 다른 말씀","2016-01-01")));
        SermonCatalog.Snapshot found=catalog.snapshot("","",0,"영적생활",new HashSet<>(titles));
        check(found.entries.size()==2&&found.years.equals(Arrays.asList(2018,2017)),
            "publisher matches and related-title suggestions are both discoverable with correct years");
        check(found.topicKinds.get("seq:1")==SermonPublisher.PUBLISHER_TITLE&&found.topicKinds.get("seq:2")==SermonPublisher.RELATED_TITLE,
            "publisher-title matches are distinguished from title-based suggestions");
        SermonCatalog.Snapshot fallback=catalog.snapshot("","",0,"영적생활",Collections.emptySet());
        check(fallback.entries.size()==1&&fallback.entries.get(0).id.equals("2"),
            "publisher lookup failure still leaves clearly classified title suggestions");
        System.out.println("SERMON_PUBLISHER_PASS");
    }
}
