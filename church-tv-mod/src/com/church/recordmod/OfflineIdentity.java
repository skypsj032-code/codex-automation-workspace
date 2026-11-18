package com.church.recordmod;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Keeps stable video IDs while recognizing downloads created by earlier versions. */
final class OfflineIdentity {
    private static final String AUDIO="audio:";
    static String key(String content,String title,String date,String url){
        return content!=null&&content.matches("seq:[0-9]+")?"sermon:"+content.substring(4):legacyKey(title,date,url);
    }
    static String key(String content,String title,String date,String url,boolean audioOnly){
        return (audioOnly?AUDIO:"")+key(content,title,date,url);
    }
    static boolean isAudio(String id){return id!=null&&id.startsWith(AUDIO);}
    static String legacyKey(String title,String date,String url){
        String name=title==null?"":title.trim(),day=date==null?"":date.trim();
        String input=name+"\n"+day+(name.isEmpty()?"\n"+(url==null?"":url):"");
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder out=new StringBuilder();
            for(byte b:hash){int n=b&255;out.append(Character.forDigit(n>>>4,16)).append(Character.forDigit(n&15,16));}
            return out.toString();
        }catch(Exception impossible){throw new IllegalStateException(impossible);}
    }
    static boolean matches(String id,String oldTitle,String oldDate,String content,String title,String alt,String date,String url){
        return matches(id,oldTitle,oldDate,content,title,alt,date,url,false);
    }
    static boolean matches(String id,String oldTitle,String oldDate,String content,String title,String alt,String date,String url,boolean audioOnly){
        if(isAudio(id)!=audioOnly)return false;
        if(audioOnly)id=id.substring(AUDIO.length());
        String saved=id==null?"":id;
        if(!saved.isEmpty()&&saved.equals(key(content,title,date,url)))return true;
        if(saved.startsWith("sermon:"))return false;
        if(!saved.isEmpty()&&saved.equals(legacyKey(title,date,url)))return true;
        if(!saved.isEmpty()&&alt!=null&&!alt.isEmpty()&&saved.equals(legacyKey(alt,date,url)))return true;
        return saved.isEmpty()&&date!=null&&!date.isEmpty()&&date.equals(oldDate)&&
            ((title!=null&&title.equals(oldTitle))||(alt!=null&&!alt.isEmpty()&&alt.equals(oldTitle)));
    }
}
