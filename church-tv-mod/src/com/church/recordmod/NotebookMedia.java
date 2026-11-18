package com.church.recordmod;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.IOException;
import java.util.Locale;

/** Prepares a readable audio source without changing or uploading the original. */
final class NotebookMedia {
    static final class Prepared {
        final Uri uri;final String name,mime;final long bytes;final File temporary;
        Prepared(Uri uri,String name,String mime,long bytes){this(uri,name,mime,bytes,null);}
        Prepared(Uri uri,String name,String mime,long bytes,File temporary){
            this.uri=uri;this.name=name;this.mime=mime;this.bytes=bytes;this.temporary=temporary;
        }
    }
    private NotebookMedia(){}
    static Prepared videoAudio(Context context,Uri source,String displayName)throws IOException{
        File directory=SavedPlaybackProvider.recoveryDirectory(context);
        String stem=displayName==null?"말씀":displayName.replaceAll("\\.[^.]+$","");
        stem=stem.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]","_").trim();
        if(stem.length()>40)stem=stem.substring(0,40);
        if(stem.isEmpty())stem="말씀";
        File output=File.createTempFile("notebook_"+stem+"_", ".m4a",directory);
        try{
            StreamFinalizer.remux(context,source,output,true);
            if(Thread.currentThread().isInterrupted())throw new IOException("음성 준비가 중단되었습니다");
            return new Prepared(SavedPlaybackProvider.uriFor(output),stem+"_NotebookLM.m4a","audio/mp4",output.length(),output);
        }catch(Exception error){
            output.delete();
            if(error instanceof IOException)throw (IOException)error;
            throw new IOException("영상에서 음성을 추출하지 못했습니다",error);
        }
    }
    static long size(Context context,Uri uri){
        try(Cursor c=context.getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))return c.getLong(0);
        }catch(Exception ignored){}
        return -1;
    }
    static String name(Context context,Uri uri){
        try(Cursor c=context.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))return c.getString(0);
        }catch(Exception ignored){}
        String last=uri==null?null:uri.getLastPathSegment();return last==null?"선택한 파일":last;
    }
    static String audioMime(String mime,String name){
        if(mime!=null&&mime.toLowerCase(Locale.ROOT).startsWith("audio/"))return mime;
        String value=name==null?"":name.toLowerCase(Locale.ROOT);
        if(value.endsWith(".m4a"))return "audio/mp4";
        if(value.endsWith(".mp3"))return "audio/mpeg";
        if(value.endsWith(".wav"))return "audio/wav";
        if(value.endsWith(".aac"))return "audio/aac";
        if(value.endsWith(".ogg")||value.endsWith(".opus"))return "audio/ogg";
        return "audio/*";
    }
    static void saveCopy(Context context,Uri source,Uri destination)throws IOException{
        if(source==null||destination==null||source.equals(destination))
            throw new IOException("원본과 다른 위치에 새 파일로 저장해 주세요");
        ContentResolver resolver=context.getContentResolver();
        try(InputStream in=resolver.openInputStream(source);OutputStream out=resolver.openOutputStream(destination,"w")){
            if(in==null||out==null)throw new IOException("파일을 열 수 없습니다");
            byte[] buffer=new byte[65536];int n;
            while((n=in.read(buffer))!=-1){
                if(Thread.currentThread().isInterrupted())throw new IOException("저장이 중단되었습니다");
                out.write(buffer,0,n);
            }
            out.flush();
        }
    }
}
