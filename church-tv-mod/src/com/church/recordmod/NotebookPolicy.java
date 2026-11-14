package com.church.recordmod;

import java.net.URI;
import java.util.Locale;

/** Public NotebookLM handoff rules; no private Google APIs or account data. */
final class NotebookPolicy {
    static final int UNSUPPORTED=0,AUDIO=1,VIDEO=2;
    static final long MAX_SOURCE_BYTES=200_000_000L;
    private NotebookPolicy(){}
    static String notebookUrl(String input){
        if(input==null)return "";
        try{
            URI u=URI.create(input.trim());
            String host=u.getHost();
            if(!"https".equalsIgnoreCase(u.getScheme())||host==null||u.getUserInfo()!=null||
               (u.getPort()!=-1&&u.getPort()!=443))return "";
            host=host.toLowerCase(Locale.ROOT);
            if(!host.equals("notebook.google.com")&&!host.equals("notebooklm.google.com"))return "";
            String path=u.getRawPath();
            if(path==null||!path.matches("/notebook/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/?"))return "";
            if(path.endsWith("/"))path=path.substring(0,path.length()-1);
            return "https://"+host+path;
        }catch(IllegalArgumentException error){return "";}
    }
    static int kind(String mime,String name){
        String type=mime==null?"":mime.toLowerCase(Locale.ROOT);
        if(type.startsWith("audio/"))return AUDIO;
        if(type.startsWith("video/"))return VIDEO;
        if(!type.isEmpty()&&!type.equals("application/octet-stream")&&!type.equals("*/*"))return UNSUPPORTED;
        String n=name==null?"":name.toLowerCase(Locale.ROOT);
        if(n.matches(".*\\.(m4a|aac|mp3|wav|ogg|opus|flac|amr|3gp)$"))return AUDIO;
        if(n.matches(".*\\.(mp4|m4v|m2ts|ts|webm|mkv|mov|avi)$"))return VIDEO;
        return UNSUPPORTED;
    }
    static boolean tooLarge(long bytes){return bytes>MAX_SOURCE_BYTES;}
}
