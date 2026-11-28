package com.church.recordmod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class VideoSearchTest {
    private static void check(boolean matches,String reason){if(!matches)throw new AssertionError(reason);}

    public static void main(String[] args){
        check(VideoSearch.matches("생축같이 드려진 예수 그리스도","예수그리스도"),"joined query matches a spaced title");
        check(VideoSearch.matches("예수그리스도"," 예수\u00a0그리\t스도 "),"spacing variants work in either direction");
        check(VideoSearch.matches("GOODNESS\u3000of God","goodnessOFgod"),"English case and full-width spacing");
        check(!VideoSearch.matches("예수 그리스도의 은혜","예수 그리스도를 믿자"),"no partial phrase false positive");
        check(!VideoSearch.matches("예수 그리스도"," \u00a0"),"a blank query cannot match the catalog");
        String anchor=VideoSearch.anchor("예수 그리스도");
        check(anchor.codePointCount(0,anchor.length())==1&&"예 수 그 리 스 도".contains(anchor),
            "the additional server query must match even when every letter is spaced");

        List<String> history=new ArrayList<>(Arrays.asList("예수 그리스도","지난 검색"));
        VideoSearch.remember(history,"예수그리스도");
        check(history.equals(Arrays.asList("예수그리스도","지난 검색")),"folded duplicates are moved without duplicating");
        VideoSearch.remove(history,"예수 그리스도");
        check(history.equals(Arrays.asList("지난 검색")),"each history item can be removed");
        for(int n=0;n<30;n++)VideoSearch.remember(history,"검색 "+n);
        VideoSearch.remember(history,"\u3000");
        check(history.size()==12&&history.get(0).equals("검색 29"),"history is bounded and excludes blanks");
        System.out.println("VIDEO_SEARCH_PASS");
    }
}
