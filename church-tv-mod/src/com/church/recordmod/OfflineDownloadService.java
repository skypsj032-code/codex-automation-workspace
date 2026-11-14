package com.church.recordmod;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.Locale;

/** Foreground VOD download; incomplete and protected streams are never published. */
public final class OfflineDownloadService extends Service {
    private static final String START="com.church.recordmod.DOWNLOAD_START";
    private static final String CANCEL="com.church.recordmod.DOWNLOAD_CANCEL";
    private static final String CHANNEL="logosbox_offline_download";
    private static final int ID=9240;
    private static volatile boolean active;
    private static volatile String publicStatus="";
    private volatile boolean cancelled;
    private volatile Thread task;
    private volatile long lastNotice;
    private volatile String notificationTitle="";
    private volatile int latestStartId;
    static boolean isActive(){return active;}
    static String status(){return publicStatus;}
    static synchronized boolean start(Context context,String url,String title,String date){
        if(active||url==null||!(url.startsWith("https://")||url.startsWith("http://")))return false;
        active=true;publicStatus="다운로드 준비 중";
        try{
            Intent i=new Intent(context,OfflineDownloadService.class).setAction(START);
            i.putExtra("url",url);i.putExtra("title",title);i.putExtra("date",date);
            if(Build.VERSION.SDK_INT>=26)context.startForegroundService(i);else context.startService(i);
            return true;
        }catch(Exception error){active=false;return false;}
    }
    @Override public void onCreate(){
        super.onCreate();
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"오프라인 영상 다운로드",
                NotificationManager.IMPORTANCE_LOW));
        }
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        latestStartId=startId;
        if(intent==null){active=false;stopSelf();return START_NOT_STICKY;}
        if(CANCEL.equals(intent.getAction())){
            cancelled=true;Thread running=task;if(running!=null)running.interrupt();else{active=false;stopSelf();}
            return START_NOT_STICKY;
        }
        if(!START.equals(intent.getAction())||task!=null)return START_NOT_STICKY;
        String url=intent.getStringExtra("url"),title=intent.getStringExtra("title"),date=intent.getStringExtra("date");
        if(url==null||!(url.startsWith("http://")||url.startsWith("https://"))){active=false;stopSelf();return START_NOT_STICKY;}
        active=true;cancelled=false;
        notificationTitle=title==null||title.trim().isEmpty()?"영상":title;
        publicStatus="다운로드 준비 중";
        startForeground(ID,notification("다운로드 준비 중",true));
        task=new Thread(()->download(url,notificationTitle,date),"LogosboxOfflineDownload");
        task.start();
        return START_NOT_STICKY;
    }
    private void download(String url,String title,String date){
        File raw=null,converted=null;
        PowerManager.WakeLock wake=null;
        String result="다운로드를 완료하지 못했습니다";
        try{
            PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
            if(power!=null){wake=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Logosbox:OfflineDownload");wake.acquire(6L*60*60*1000);}
            raw=OfflineStore.temporary(this,".part");
            final File work=raw;
            OfflineTransfer.Result transfer=OfflineTransfer.download(url,raw,(finished,total,bytes)->{
                if(work.getParentFile().getUsableSpace()<96L*1024L*1024L)
                    throw new IOException("저장 공간이 부족합니다");
                long now=System.currentTimeMillis();
                if(now-lastNotice>1200){
                    lastNotice=now;
                    String count=total>0?finished+"/"+total+" 조각 · ":"";
                    update(count+String.format(Locale.KOREA,"%.1f MB",bytes/1048576d)+" 받는 중");
                }
            },()->cancelled);
            if(cancelled)throw new IOException("다운로드가 취소되었습니다");
            update("완전한 영상인지 확인 중");
            Tracks source=tracks(raw);
            if(!source.audio&&!source.video)throw new IOException("재생할 수 있는 영상이나 음성이 없습니다");
            File finished=raw;
            String ext,mime;
            if(transfer.kind==OfflineTransfer.Kind.HLS_TS){
                if(raw.getParentFile().getUsableSpace()<raw.length()+64L*1024L*1024L)
                    throw new IOException("영상 변환에 필요한 저장 공간이 부족합니다");
                converted=OfflineStore.temporary(this,source.video?".mp4":".m4a");
                try{
                    StreamFinalizer.remux(raw,converted,!source.video);
                    StreamFinalizer.verifyPlayable(converted,!source.video,source.video&&source.audio);
                    finished=converted;ext=source.video?".mp4":".m4a";
                    mime=source.video?"video/mp4":"audio/mp4";
                }catch(Exception unsupported){
                    if(converted!=null){converted.delete();converted=null;}
                    // Some compatible MPEG-TS files cannot be remuxed on a
                    // particular phone; keep only a source the extractor can read.
                    StreamFinalizer.verifyPlayable(raw,!source.video,source.video&&source.audio);
                    finished=raw;
                    try{ext=extension(raw,source.video);}
                    catch(IOException unknown){ext=".m2ts";}
                    mime=mime(ext,source.video);
                }
            }else if(transfer.kind==OfflineTransfer.Kind.HLS_FMP4){
                ext=source.video?".mp4":".m4a";mime=source.video?"video/mp4":"audio/mp4";
                StreamFinalizer.verifyPlayable(raw,!source.video,source.video&&source.audio);
            }else{
                ext=extension(raw,source.video);
                mime=mime(ext,source.video);
                StreamFinalizer.verifyPlayable(raw,!source.video,source.video&&source.audio);
            }
            Tracks savedTracks=tracks(finished);
            if(transfer.durationMs>0&&savedTracks.durationMs>0&&!ext.equals(".m2ts")&&
               savedTracks.durationMs+5000<transfer.durationMs*0.9)
                throw new IOException("저장한 영상 길이가 원본과 달라 완료하지 않았습니다");
            if(cancelled)throw new IOException("다운로드가 취소되었습니다");
            OfflineStore.Item saved=OfflineStore.commit(this,finished,title,mime,date,ext);
            if(finished==raw)raw=null;else if(finished==converted)converted=null;
            result="저장 완료 · 보관함에서 오프라인 재생";
            android.util.Log.i("LogosboxOffline","DOWNLOAD_COMPLETE "+saved.filename);
        }catch(Exception error){
            String reason=error.getMessage();
            result=cancelled?"다운로드 취소됨":"다운로드 실패 · "+(reason==null?"다시 시도해 주세요":reason);
            android.util.Log.w("LogosboxOffline","Download did not complete",error);
        }finally{
            if(raw!=null)raw.delete();if(converted!=null)converted.delete();
            if(wake!=null&&wake.isHeld())wake.release();
            publicStatus=result;
            try{NotificationManager manager=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
                manager.notify(ID+1,notification(result,false));}catch(Exception ignored){}
            if(Build.VERSION.SDK_INT>=24)stopForeground(STOP_FOREGROUND_REMOVE);else stopForeground(true);
            int finishedId;
            synchronized(OfflineDownloadService.class){active=false;task=null;finishedId=latestStartId;}
            stopSelfResult(finishedId);
        }
    }
    private static final class Tracks {boolean video,audio;long durationMs;}
    private Tracks tracks(File file)throws IOException{
        MediaExtractor extractor=new MediaExtractor();Tracks result=new Tracks();
        try{
            extractor.setDataSource(file.getAbsolutePath());
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat format=extractor.getTrackFormat(i);
                String type=format.getString(MediaFormat.KEY_MIME);
                if(type==null)continue;
                boolean audio=type.startsWith("audio/"),video=type.startsWith("video/");
                if(!audio&&!video)continue;
                if(format.containsKey(MediaFormat.KEY_DURATION)){
                    long ms=format.getLong(MediaFormat.KEY_DURATION)/1000;
                    result.durationMs=Math.max(result.durationMs,ms);
                }
                extractor.selectTrack(i);extractor.seekTo(0,MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                java.nio.ByteBuffer sample=java.nio.ByteBuffer.allocate(4*1024*1024);
                if(extractor.readSampleData(sample,0)<=0)throw new IOException("영상 데이터가 불완전합니다");
                extractor.unselectTrack(i);
                result.audio|=audio;result.video|=video;
            }
            return result;
        }catch(IOException error){throw error;}
        catch(Exception error){throw new IOException("저장한 영상을 열어 확인하지 못했습니다",error);}
        finally{extractor.release();}
    }
    private static String extension(File file,boolean video)throws IOException{
        byte[] head=new byte[32];int n;
        try(FileInputStream in=new FileInputStream(file)){n=in.read(head);}
        if(n>=8&&head[4]=='f'&&head[5]=='t'&&head[6]=='y'&&head[7]=='p')return video?".mp4":".m4a";
        if(n>=4&&head[0]=='O'&&head[1]=='g'&&head[2]=='g'&&head[3]=='S')return ".ogg";
        if(n>=4&&(head[0]&255)==0x1a&&(head[1]&255)==0x45&&(head[2]&255)==0xdf&&(head[3]&255)==0xa3)return ".webm";
        if(n>=3&&head[0]=='I'&&head[1]=='D'&&head[2]=='3')return ".mp3";
        if(n>=2&&(head[0]&255)==0xff&&(head[1]&0xf6)==0xf0)return ".aac";
        if(n>=2&&(head[0]&255)==0xff&&(head[1]&0xe0)==0xe0)return ".mp3";
        if(n>=1&&(head[0]&255)==0x47)return ".m2ts";
        throw new IOException("이 파일 형식은 오프라인 저장을 지원하지 않습니다");
    }
    private static String mime(String extension,boolean video){
        if(".mp4".equals(extension))return "video/mp4";
        if(".m4a".equals(extension))return "audio/mp4";
        if(".mp3".equals(extension))return "audio/mpeg";
        if(".aac".equals(extension))return "audio/aac";
        if(".ogg".equals(extension))return video?"video/ogg":"audio/ogg";
        if(".webm".equals(extension))return video?"video/webm":"audio/webm";
        return video?"video/mp2t":"audio/mp2t";
    }
    private void update(String text){
        publicStatus=text;
        try{((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(ID,notification(text,true));}
        catch(Exception ignored){}
    }
    private Notification notification(String status,boolean ongoing){
        Intent open=new Intent(this,RecordingLibraryActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags=PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0);
        PendingIntent target=PendingIntent.getActivity(this,ID,open,flags);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        b.setSmallIcon(ongoing?android.R.drawable.stat_sys_download:android.R.drawable.stat_sys_download_done)
            .setContentTitle(notificationTitle).setContentText(status).setStyle(new Notification.BigTextStyle().bigText(status))
            .setContentIntent(target).setOngoing(ongoing).setOnlyAlertOnce(true);
        if(ongoing){
            Intent cancel=new Intent(this,OfflineDownloadService.class).setAction(CANCEL);
            b.addAction(android.R.drawable.ic_delete,"취소",PendingIntent.getService(this,ID+2,cancel,flags));
        }else b.setAutoCancel(true);
        return b.build();
    }
    @Override public void onDestroy(){cancelled=true;Thread running=task;if(running!=null)running.interrupt();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
