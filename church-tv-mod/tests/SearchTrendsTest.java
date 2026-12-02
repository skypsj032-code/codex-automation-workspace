package com.church.recordmod;

public final class SearchTrendsTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}

    public static void main(String[] args){
        check(!SearchTrendsPolicy.needsDeclineMigration(false,false),"missing consent key does not need migration");
        check(SearchTrendsPolicy.needsDeclineMigration(true,false),"prior opt-out needs migration");
        check(!SearchTrendsPolicy.needsDeclineMigration(true,true),"already opted in needs no migration");
        check(SearchTrendsPolicy.participates(),"search ranking participation is always on");
        System.out.println("SEARCH_TRENDS_PASS");
    }
}