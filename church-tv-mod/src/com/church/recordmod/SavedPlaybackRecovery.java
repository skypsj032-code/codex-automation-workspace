package com.church.recordmod;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * An independent retry path for recordings that Android VideoView could not
 * open from MediaStore (notably MPEG-TS on older Samsung Android builds).
 *
 * Does NOT overwrite user recordings or try to decode protected sources.
 */
public final class SavedPlaybackRecovery {
    private SavedPlaybackRecovery(){}
    public interface Progress { void update(String message); }
    public static final class Result {
        public final Uri playbackUri;
        public final File captured;
        public final File converted;
        public final String description;
        Result(Uri u,File c,File m,String d){
            playbackUri=u;captured=c;converted=m;description=d;
        }
        public void deleteTemporary(){
            if(captured!=null)captured.delete();
            if(converted!=null)converted.delete();
        }
    }
    private static long sourceSize(Context context,Uri uri){
        try(Cursor c=context.getContentResolver().query(
                uri,new String[]{OpenableColumns.SIZE},null,null,null)){
            if(c!=null&&c.moveToFirst())return c.getLong(0);
        }catch(Exception ignored){}
        return -1;
    }
    public static Result recover(Context context,Uri source,String mime,String fileName,
                                 Progress progress)throws IOException {
        File folder=SavedPlaybackProvider.recoveryDirectory(context);
        long length=sourceSize(context,source);
        long available=folder.getUsableSpace();
        if(available<96L*1024L*1024L||
            (length>0 && length>available-64L*1024L*1024L))
            throw new IOException("복구 재시도에 필요한 임시 저장 공간이 부족합니다");
        String lower=fileName==null?"":fileName.toLowerCase(java.util.Locale.US);
        boolean ts="video/mp2t".equals(mime) ||
            lower.endsWith(".m2ts")||lower.endsWith(".ts");
        File input=File.createTempFile("saved_retry_",ts?".ts":".mp4",folder);
        File mp4=null;
        try{
            if(progress!=null)progress.update("원본 저장파일을 다시 읽고 있어요...");
            try(InputStream in=context.getContentResolver().openInputStream(source);
                FileOutputStream out=new FileOutputStream(input)){
                if(in==null)throw new IOException("녹화 파일을 열 수 없습니다");
                byte[] block=new byte[131072];int count;long total=0;
                while((count=in.read(block))!=-1){
                    if(Thread.currentThread().isInterrupted())
                        throw new IOException("재생 복구가 중단됐습니다");
                    out.write(block,0,count);total+=count;
                    if(folder.getUsableSpace()<24L*1024L*1024L)
                        throw new IOException("녹화파일 복구 중 저장공간이 부족합니다");
                    if(progress!=null && length>0 && total%(8*1024*1024)<131072)
                        progress.update("원본 파일 확인 중 · "+(int)(total*100/length)+"%");
                }
            }
            if(input.length()<1024)
                throw new IOException("녹화 파일 크기가 너무 작습니다 ("+input.length()+"B)");
            if(progress!=null)progress.update("MP4 호환 형식으로 다시 열어보는 중...");
            long minimum=2*input.length()+32L*1024L*1024L;
            if(folder.getUsableSpace()>minimum){
                mp4=File.createTempFile("saved_repaired_",".mp4",folder);
                try{
                    StreamFinalizer.remux(input,mp4,false);
                    if(progress!=null)progress.update("MP4 재구성 성공 · 재생 중...");
                    return new Result(SavedPlaybackProvider.uriFor(mp4),input,mp4,
                        "녹화 파일을 MP4로 다시 구성해 재생합니다. 원본은 유지됩니다.");
                }catch(Exception remuxError){
                    android.util.Log.w("LogosboxSavedPlayback",
                        "Remux was not possible; retrying local copy",remuxError);
                    mp4.delete();
                    mp4=null;
                }
            }
            // The container itself may still be playable when the MediaStore
            // URI was rejected; copy is served as a readable content URI.
            if(progress!=null)progress.update(ts?
                "TS 원본으로 재생을 다시 시도합니다":"로컬 원본으로 재생을 다시 시도합니다");
            return new Result(SavedPlaybackProvider.uriFor(input),input,null,
                ts?"MPEG-TS 원본을 다시 열어보는 중입니다":"MP4 파일을 다시 열어보는 중입니다");
        }catch(Exception ex){
            input.delete();
            if(mp4!=null)mp4.delete();
            if(ex instanceof IOException)throw (IOException)ex;
            throw new IOException("녹화 재생 복구 중 오류: "+ex.getMessage(),ex);
        }
    }
}
