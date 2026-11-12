package com.church.recordmod;

import java.util.Calendar;

/** Pure overlap rules for one-time, daily and weekly recording windows. */
public final class SchedulePolicy {
    private static final long DAY=24L*60L*60L*1000L;
    private SchedulePolicy(){}

    public static long nextOccurrence(long at,String repeat,long after){
        if("once".equals(repeat))return at>after?at:-1;
        int days="daily".equals(repeat)?1:"weekly".equals(repeat)?7:0;
        if(days==0)return -1;
        if(at>after)return at;
        Calendar c=Calendar.getInstance();
        c.setTimeInMillis(at);
        // Jump near the requested date, then adjust using Calendar so local
        // time remains stable through timezone and daylight-saving changes.
        long occurrences=Math.max(0,(after-at)/(days*DAY)-2);
        long skipDays=occurrences*days;
        while(skipDays>0){
            int part=(int)Math.min(skipDays,1000000L);
            c.add(Calendar.DAY_OF_YEAR,part);skipDays-=part;
        }
        while(c.getTimeInMillis()<=after)c.add(Calendar.DAY_OF_YEAR,days);
        return c.getTimeInMillis();
    }

    public static boolean overlaps(long atA,int minutesA,String repeatA,
                                   long atB,int minutesB,String repeatB,long now){
        if(minutesA<=0||minutesB<=0)return false;
        long durationA=minutesA*60000L,durationB=minutesB*60000L;
        long anchor=Math.max(now,Math.max(atA,atB));
        long after=anchor-Math.max(durationA,durationB)-1;
        long horizon=anchor+9*DAY+Math.max(durationA,durationB);
        long a=nextOccurrence(atA,repeatA,after),b=nextOccurrence(atB,repeatB,after);
        int steps=0;
        while(a>=0&&b>=0&&a<=horizon&&b<=horizon&&steps++<100){
            if(a<b+durationB&&b<a+durationA)return true;
            if(a+durationA<=b)a=nextOccurrence(atA,repeatA,a);
            else b=nextOccurrence(atB,repeatB,b);
        }
        return false;
    }
}
