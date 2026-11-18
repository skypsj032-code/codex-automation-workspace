package com.church.recordmod;

import java.util.Calendar;
import java.util.TimeZone;

/** Host-side tests run with the JDK; no Android or emulator is required. */
public final class SchedulePolicyTest {
    private static long at(int y,int m,int d,int hour,int minute){
        Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        c.clear();c.set(y,m-1,d,hour,minute,0);return c.getTimeInMillis();
    }
    private static void expect(boolean actual,boolean expected,String message){
        if(actual!=expected)throw new AssertionError(message+": "+actual);
    }
    public static void main(String[] args){
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        long now=at(2026,11,12,8,0);
        long morning=at(2026,11,13,9,0);
        expect(SchedulePolicy.overlaps(morning,120,"once",morning+60*60000L,60,"once",now),true,"overlapping once");
        expect(SchedulePolicy.overlaps(morning,120,"once",morning+120*60000L,60,"once",now),false,"adjacent once");
        expect(SchedulePolicy.overlaps(morning,60,"daily",morning+30*60000L,60,"weekly",now),true,"daily and weekly overlap");
        expect(SchedulePolicy.overlaps(morning,30,"daily",morning+60*60000L,30,"weekly",now),false,"daily and weekly separate");
        long old=at(2023,1,1,9,0),future=at(2026,12,1,9,30);
        expect(SchedulePolicy.overlaps(old,60,"daily",future,30,"once",now),true,"old recurring schedule");
        expect(SchedulePolicy.overlaps(old,1,"daily",future,365*24*60,"once",now),true,"long booking overlaps the next day's short reservation");
        expect(SchedulePolicy.overlaps(morning,1,"once",morning+60000,365*24*60,"once",now),false,"one minute adjacent to a long booking");
        System.out.println("SCHEDULE_CONFLICT_POLICY_PASS");
    }
}
