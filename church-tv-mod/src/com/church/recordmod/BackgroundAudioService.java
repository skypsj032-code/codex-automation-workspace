package com.church.recordmod;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Foreground audio playback survives the screen turning off. */
public class BackgroundAudioService extends Service {
    public static final String ACTION_PLAY="com.church.recordmod.AUDIO_PLAY";
    public static final String ACTION_STOP="com.church.recordmod.AUDIO_STOP";
    public static final String EXTRA_URL="media_url";
    public static final String EXTRA_POSITION="position_ms";
    private static final String CHANNEL="church_audio_v1";
    private static final int ID=9201;
    private MediaPlayer player;

    @Override public void onCreate() {
        super.onCreate();
        if(Build.VERSION.SDK_INT>=26) {
            NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,
                "연세중앙교회 백그라운드 재생",NotificationManager.IMPORTANCE_LOW));
        }
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if(intent==null)return START_NOT_STICKY;
        if(ACTION_STOP.equals(intent.getAction())){
            release();stopForeground(true);stopSelf();return START_NOT_STICKY;
        }
        final String url=intent.getStringExtra(EXTRA_URL);
        if(!ACTION_PLAY.equals(intent.getAction())||url==null||
           !(url.startsWith("https://")||url.startsWith("http://"))) {
            stopSelf();return START_NOT_STICKY;
        }
        ForegroundServiceNotifications.promote(this, ID, notification(),
            ForegroundServiceNotifications.TYPE_MEDIA_PLAYBACK);
        release();
        try {
            final int position=Math.max(0,intent.getIntExtra(EXTRA_POSITION,0));
            player=new MediaPlayer();
            player.setAudioStreamType(AudioManager.STREAM_MUSIC);
            player.setWakeMode(getApplicationContext(),PowerManager.PARTIAL_WAKE_LOCK);
            player.setDataSource(this,Uri.parse(url));
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer p) {
                    try {if(position>0)p.seekTo(position);p.start();}
                    catch(Exception ex){stopSelf();}
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer p,int what,int extra) {
                    stopSelf();return true;
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer p){stopSelf();}
            });
            player.prepareAsync();
        }catch(Exception e){release();stopSelf();}
        return START_NOT_STICKY;
    }

    private Notification notification() {
        Intent stop=new Intent(this,BackgroundAudioService.class);
        stop.setAction(ACTION_STOP);
        int flags=PendingIntent.FLAG_UPDATE_CURRENT;
        if(Build.VERSION.SDK_INT>=23)flags|=PendingIntent.FLAG_IMMUTABLE;
        PendingIntent action=PendingIntent.getService(this,21,stop,flags);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?
            new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        return b.setSmallIcon(android.R.drawable.ic_media_play)
           .setContentTitle("연세중앙교회 음성 재생")
           .setContentText("화면 잠금 후에도 음성이 유지됩니다")
           .setOngoing(true)
           .addAction(android.R.drawable.ic_media_pause,"중지",action)
           .build();
    }

    private void release() {
        if(player!=null) {
            try{player.reset();}catch(Exception ignored){}
            try{player.release();}catch(Exception ignored){}
            player=null;
        }
    }
    @Override public void onTaskRemoved(Intent rootIntent){
        release();stopForeground(true);stopSelf();
        super.onTaskRemoved(rootIntent);
    }
    @Override public void onDestroy(){release();super.onDestroy();}
    @Override public IBinder onBind(Intent intent){return null;}
}
