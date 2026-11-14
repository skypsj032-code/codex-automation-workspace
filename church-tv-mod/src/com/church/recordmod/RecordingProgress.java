package com.church.recordmod;

import java.util.Locale;

/** Formatting and timing for capture status shown in-app and on widgets. */
final class RecordingProgress {
    private RecordingProgress(){}
    static String status(String message,long start,long now,long bytes,boolean active,boolean finishing){
        if(!active||finishing||start<=0)return message;
        long seconds=Math.max(0,now-start)/1000;
        return message+" · "+String.format(Locale.KOREA,"%02d:%02d:%02d · %.1f MB",
            seconds/3600,(seconds/60)%60,seconds%60,Math.max(0,bytes)/1048576.0);
    }
}
