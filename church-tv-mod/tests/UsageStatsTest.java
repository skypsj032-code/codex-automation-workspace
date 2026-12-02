package com.church.recordmod;

public final class UsageStatsTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}

    public static void main(String[] args){
        check(UsageStatsPolicy.sharingEnabled(true),"sharing on");
        check(!UsageStatsPolicy.sharingEnabled(false),"sharing off");
        check(SearchTrendsPolicy.participates(true),"sharing on participates");
        check(!SearchTrendsPolicy.participates(false),"sharing off opts out");
        check(SearchTrendsPolicy.needsDeclineMigration(true,false),"legacy opt-out migration");
        check(!SearchTrendsPolicy.needsDeclineMigration(false,false),"no legacy key");
        System.out.println("USAGE_STATS_PASS");
    }
}