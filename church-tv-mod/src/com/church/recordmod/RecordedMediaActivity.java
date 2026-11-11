package com.church.recordmod;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

/** Plays completed app recordings opened by tapping the result notification. */
public final class RecordedMediaActivity extends Activity {
    public static final String EXTRA_MEDIA_URI="recorded_media_uri";
    public static final String EXTRA_MIME="recorded_media_mime";
    public static final String EXTRA_FILENAME="recorded_media_name";
    private static final int BG=AppleStyle.CANVAS;
    private static final int TEXT=AppleStyle.INK;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private VideoView video;
    private FrameLayout rootFrame;
    private FrameLayout videoSlot;
    private MediaPlayer audio;
    private SeekBar progress;
    private TextView position;
    private TextView status;
    private View controls;
    private Uri saved;
    private String mime;
    private String name;
    private boolean audioFile;
    private boolean userPaused=false;
    private boolean pip=false;
    private boolean preparing=false;
    private final Runnable ticker=new Runnable(){
        @Override public void run(){
            if(audio!=null&&progress!=null){
                try{
                    int duration=audio.getDuration();
                    if(duration>0){
                        progress.setMax(duration);
                        progress.setProgress(audio.getCurrentPosition());
                        if(position!=null)position.setText(formatTime(audio.getCurrentPosition())+
                            " / "+formatTime(duration));
                    }
                }catch(Exception ignored){}
                ui.postDelayed(this,650);
            }
        }
    };

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        AppSettings.base(this);
        AppleStyle.window(this);
        Intent i=getIntent();
        String raw=i.getStringExtra(EXTRA_MEDIA_URI);
        mime=i.getStringExtra(EXTRA_MIME);
        name=i.getStringExtra(EXTRA_FILENAME);
        if(name==null)name="녹화 파일";
        if(mime==null)mime="video/mp4";
        audioFile=mime.startsWith("audio/");
        if(raw==null || raw.isEmpty()){
            Toast.makeText(this,"저장된 파일 경로를 찾을 수 없습니다",Toast.LENGTH_LONG).show();
            finish();return;
        }
        saved=Uri.parse(raw);
        // The user selected a different recording from the notification.
        // Pause the previous live video by this explicit action so two
        // programs don't produce overlapping sound.
        PlaybackSessionService session=PlaybackSessionService.get();
        if(session!=null && session.isPlaying())session.userPause();
        build();
        startSavedMedia();
        if(i.getBooleanExtra("share_now",false))
            ui.postDelayed(()->shareMedia(),350);
    }

    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private TextView text(String value,int size){
        TextView t=new TextView(this);
        t.setText(value);t.setTextColor(TEXT);t.setTextSize(size);
        return t;
    }
    private Button button(String label){
        return AppleStyle.button(this,label,false);
    }
    private String formatTime(int ms){
        int sec=Math.max(0,ms/1000);
        return String.format(java.util.Locale.US,"%02d:%02d",sec/60,sec%60);
    }
    private void build(){
        FrameLayout frame=new FrameLayout(this);
        rootFrame=frame;
        frame.setBackgroundColor(BG);
        setContentView(frame);
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(12),dp(12),dp(12),dp(12));
        frame.addView(content,new FrameLayout.LayoutParams(-1,-1));
        controls=content;
        TextView title=text(name,20);
        title.setTypeface(null,Typeface.BOLD);
        title.setMaxLines(2);
        content.addView(title,new LinearLayout.LayoutParams(-1,dp(68)));
        if(audioFile){
            TextView icon=text("♫ 음성 녹음 재생",20);
            icon.setTextColor(AppleStyle.ACCENT);
            icon.setBackground(AppleStyle.rounded(this,AppleStyle.SURFACE,17));
            icon.setGravity(Gravity.CENTER);
            content.addView(icon,new LinearLayout.LayoutParams(-1,dp(155)));
            status=text("음성 파일을 여는 중…",13);
            content.addView(status,new LinearLayout.LayoutParams(-1,dp(45)));
            progress=new SeekBar(this);
            content.addView(progress,new LinearLayout.LayoutParams(-1,dp(42)));
            position=text("00:00",13);position.setGravity(Gravity.CENTER);
            content.addView(position,new LinearLayout.LayoutParams(-1,dp(35)));
            progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar b,int value,boolean user){
                    if(user&&audio!=null)audio.seekTo(value);
                }
                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){}
            });
            Button toggle=button("⏯ 재생 / 일시정지");
            toggle.setOnClickListener(v->{
                if(audio==null || preparing)return;
                if(audio.isPlaying()){userPaused=true;audio.pause();}
                else{userPaused=false;audio.start();}
            });
            AppleStyle.accent(toggle,true);
            content.addView(toggle,new LinearLayout.LayoutParams(-1,dp(48)));
        }else{
            videoSlot=new FrameLayout(this);
            videoSlot.setBackgroundColor(Color.BLACK);
            content.addView(videoSlot,new LinearLayout.LayoutParams(-1,dp(235)));
            video=new VideoView(this);
            video.setKeepScreenOn(true);
            frame.addView(video,new FrameLayout.LayoutParams(-1,dp(235)));
            videoSlot.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,oright,obottom)->positionVideo());
            videoSlot.post(this::positionVideo);
            status=text("저장한 영상 여는 중…",13);
            content.addView(status,new LinearLayout.LayoutParams(-1,dp(44)));
            Button toggle=button("⏯ 영상 재생 / 일시정지");
            toggle.setOnClickListener(v->{
                if(video==null)return;
                if(video.isPlaying()){userPaused=true;video.pause();}
                else{userPaused=false;video.start();}
            });
            content.addView(toggle,new LinearLayout.LayoutParams(-1,dp(48)));
            MediaController mc=new MediaController(this);
            mc.setAnchorView(video);
            video.setMediaController(mc);
        }
        Button share=button("파일 공유");
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(47));
        sp.topMargin=dp(13);
        content.addView(share,sp);
        share.setOnClickListener(v->shareMedia());
        Button open=button("다른 앱으로 열기");
        content.addView(open,new LinearLayout.LayoutParams(-1,dp(47)));
        open.setOnClickListener(v->openExternal());
        Button close=button("닫기");
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,dp(47));
        cp.topMargin=dp(13);
        content.addView(close,cp);
        close.setOnClickListener(v->{stopAll();finish();});
    }
    private void positionVideo(){
        if(pip||video==null||videoSlot==null||rootFrame==null)return;
        if(videoSlot.getWidth()<=0)return;
        int[] rootPos=new int[2],targetPos=new int[2];
        rootFrame.getLocationInWindow(rootPos);
        videoSlot.getLocationInWindow(targetPos);
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(
            videoSlot.getWidth(),videoSlot.getHeight());
        params.leftMargin=targetPos[0]-rootPos[0];
        params.topMargin=targetPos[1]-rootPos[1];
        video.setLayoutParams(params);
    }

    private void startSavedMedia(){
        if(audioFile){
            try{
                preparing=true;
                audio=new MediaPlayer();
                audio.setDataSource(this,saved);
                audio.setOnPreparedListener(p->{
                    preparing=false;
                    if(!userPaused){p.start();status.setText("녹음 재생 중");}
                    ui.post(ticker);
                });
                audio.setOnErrorListener((p,what,extra)->{
                    preparing=false;status.setText("음성 파일을 열 수 없습니다. 다른 앱으로 열기를 사용해 주세요.");
                    return true;
                });
                audio.prepareAsync();
            }catch(Exception e){
                preparing=false;
                status.setText("파일 열기 오류: "+e.getMessage());
            }
        }else{
            try{
                video.setVideoURI(saved);
                video.setOnPreparedListener(p->{
                    status.setText("저장한 영상 재생 중");
                    if(!userPaused)video.start();
                });
                video.setOnErrorListener((p,what,extra)->{
                    status.setText("영상 디코더가 이 파일을 지원하지 않습니다. 다른 앱으로 열어 주세요.");
                    return true;
                });
            }catch(Exception e){status.setText("저장 영상 열기 오류: "+e.getMessage());}
        }
    }
    private void shareMedia(){
        try{
            Intent send=new Intent(Intent.ACTION_SEND);
            send.setType(mime);send.putExtra(Intent.EXTRA_STREAM,saved);
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newUri(getContentResolver(),name,saved));
            startActivity(Intent.createChooser(send,"녹화 파일 공유"));
        }catch(Exception e){Toast.makeText(this,"공유할 앱을 찾지 못했습니다",Toast.LENGTH_SHORT).show();}
    }
    private void openExternal(){
        try{
            Intent open=new Intent(Intent.ACTION_VIEW);
            open.setDataAndType(saved,mime);
            open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            open.setClipData(ClipData.newUri(getContentResolver(),name,saved));
            startActivity(Intent.createChooser(open,"영상/음성 앱 선택"));
        }catch(Exception e){Toast.makeText(this,"이 파일을 지원하는 앱이 없습니다",Toast.LENGTH_SHORT).show();}
    }
    private void stopAll(){
        userPaused=true;
        ui.removeCallbacks(ticker);
        if(video!=null)try{video.stopPlayback();}catch(Exception ignored){}
        if(audio!=null){try{audio.reset();audio.release();}catch(Exception ignored){}audio=null;}
    }
    @Override public void onBackPressed(){
        // Back is a navigation action, not an implicit "stop playback".
        // Keep a completed recording visible while browsing the app.
        if(!audioFile && Build.VERSION.SDK_INT>=26 && !pip){
            try{
                boolean entered=enterPictureInPictureMode(
                    new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(16,9)).build());
                if(entered){
                    Intent home=new Intent(this,MobileHomeActivity.class);
                    home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(home);
                    return;
                }
            }catch(Exception ignored){}
        }
        super.onBackPressed();
    }

    @Override public void onResume(){
        super.onResume();
        if(Build.VERSION.SDK_INT>=31&&!audioFile){
            try{setPictureInPictureParams(new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16,9))
                .setAutoEnterEnabled(true).build());}catch(Exception ignored){}
        }
    }
    @Override protected void onUserLeaveHint(){
        super.onUserLeaveHint();
        if(Build.VERSION.SDK_INT>=26&&Build.VERSION.SDK_INT<31&&!audioFile){
            try{enterPictureInPictureMode(new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16,9)).build());}catch(Exception ignored){}
        }
    }
    @Override public void onPictureInPictureModeChanged(boolean isPiP,Configuration conf){
        super.onPictureInPictureModeChanged(isPiP,conf);
        pip=isPiP;
        if(controls!=null)controls.setVisibility(isPiP?View.GONE:View.VISIBLE);
        if(video!=null){
            if(isPiP)video.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
            else if(videoSlot!=null)videoSlot.post(this::positionVideo);
        }
    }
    @Override protected void onDestroy(){
        stopAll();
        super.onDestroy();
    }
}
