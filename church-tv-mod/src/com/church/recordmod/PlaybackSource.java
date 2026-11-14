package com.church.recordmod;
import java.util.Locale;
final class PlaybackSource {
    private PlaybackSource(){}
    static String recordingPlayerExtra(boolean live){return live?"liveUrl":"bannerUrl";}
    static boolean supported(String value){
        if(value==null)return false;
        int sep=value.indexOf("://");
        if(sep<=0)return false;
        String scheme=value.substring(0,sep).toLowerCase(Locale.US);
        if(!"http".equals(scheme)&&!"https".equals(scheme)&&!"content".equals(scheme))return false;
        int start=sep+3,end=start;
        while(end<value.length()&&"/?#".indexOf(value.charAt(end))<0)end++;
        return end>start;
    }
    static boolean isSaved(String value){
        if(!supported(value))return false;
        return value.regionMatches(true,0,"content://",0,10);
    }
}
