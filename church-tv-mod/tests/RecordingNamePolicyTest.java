package com.church.recordmod;

import java.util.Calendar;
import java.util.TimeZone;

public final class RecordingNamePolicyTest {
    private static long at(int y,int m,int d,int h,int min){
        Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        c.clear();c.set(y,m-1,d,h,min,0);return c.getTimeInMillis();
    }
    public static void main(String[] args){
        String friday=RecordingNamePolicy.generate(false,".mp4",at(2026,11,13,21,0),at(2026,11,14,0,30));
        if(!"금요철야예배_영상_20261114_003000.mp4".equals(friday))throw new AssertionError(friday);
        String wednesday=RecordingNamePolicy.generate(true,".m4a",at(2026,11,11,19,0),at(2026,11,11,21,0));
        if(!"삼일예배_음성_20261111_210000.m4a".equals(wednesday))throw new AssertionError(wednesday);
        String ordinary=RecordingNamePolicy.generate(false,".mp4",at(2026,11,13,19,0),at(2026,11,13,21,0));
        if(!ordinary.startsWith("연세중앙교회_"))throw new AssertionError(ordinary);
        System.out.println("RECORDING_NAME_POLICY_PASS");
    }
}
