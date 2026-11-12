package com.church.recordmod;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** The worship is identified by the start; the filename time remains the end. */
public final class RecordingNamePolicy {
    private RecordingNamePolicy(){}
    public static String generate(boolean audio,String extension,long startedAt,long endedAt){
        TimeZone seoul=TimeZone.getTimeZone("Asia/Seoul");
        Calendar start=Calendar.getInstance(seoul,Locale.KOREA);
        start.setTimeInMillis(startedAt);
        int day=start.get(Calendar.DAY_OF_WEEK);
        int minute=start.get(Calendar.HOUR_OF_DAY)*60+start.get(Calendar.MINUTE);
        String prefix="연세중앙교회";
        if(day==Calendar.SUNDAY)prefix="주일예배";
        else if(day==Calendar.WEDNESDAY&&minute>=19*60)prefix="삼일예배";
        else if(day==Calendar.FRIDAY&&minute>=20*60+30)prefix="금요철야예배";
        SimpleDateFormat fmt=new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.KOREA);
        fmt.setTimeZone(seoul);
        return prefix+"_"+(audio?"음성":"영상")+"_"+fmt.format(new Date(endedAt))+extension;
    }
}
