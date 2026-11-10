package com.church.recordmod;

import android.app.Activity;
import android.app.PictureInPictureParams;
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
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import java.lang.reflect.Method;

/** Touch-friendly video screen for phone, with original TV player as fallback. */
public final class MobilePlayerActivity extends Activity {
    private static final int BG=Color.rgb(10,17,28);
    private static final int PANEL=Color.rgb(23,39,56);
    private static final int WHITE=Color.rgb(241,248,251);
    private static final int SOFT=Color.rgb(156,184,204);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private ScrollView scroller;
    private FrameLayout videoFrame;
    private FrameLayout displayRoot;
    private MediaController nativeController;
    private LinearLayout topBar;
    private LinearLayout playbackActions;
    private LinearLayout recorderActions;
    private LinearLayout additionalActions;
    private Button originalFallback;
    private TextView hintView;
    private boolean pipTransition=false;
    private int originalVideoHeight=0;
    private VideoView video;
    private TextView status;
    private TextView playbackTitle;
    private Button recordVideo;
    private Button audioOnlyButton;
    private Button recordAudio;
    private String uri="";
    private String title="연세중앙교회 영상";
    private boolean live;
    private boolean prepared=false;
    private boolean audioOnly=false;
    private boolean appPaused=false;
    private boolean openingSettings=false;
    private boolean inPip=false;
    private int pausedPosition=0;
    private boolean resumeFromAudio=false;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        AppSettings.base(this);
        if(state!=null)pausedPosition=Math.max(0,state.getInt("last_video_position",0));
        identifyVideo();
        build();
        startVideo();
    }

    private void identifyVideo(){
        Intent i=getIntent();
        String url=i.getStringExtra("liveUrl");
        if(url!=null&&!url.isEmpty()){uri=url;live=true;title="라이브 생방송";return;}
        url=i.getStringExtra("bannerUrl");
        if(url!=null&&!url.isEmpty()){uri=url;live=false;title="추천 영상";return;}
        try {
            Object item=i.getSerializableExtra("Video");
            if(item!=null){
                Method get=item.getClass().getMethod("getUrl");
                Object result=get.invoke(item);
                if(result!=null)uri=String.valueOf(result);
                Method getTitle=item.getClass().getMethod("getTitle");
                Object text=getTitle.invoke(item);
                if(text!=null)title=String.valueOf(text);
            }
        }catch(Exception ignored){}
    }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    private TextView text(String value,int size,int color,boolean strong){
        TextView t=new TextView(this);
        t.setText(value);t.setTextColor(color);t.setTextSize(size);
        if(strong)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private Button button(String label){
        Button b=new Button(this);
        b.setText(label);b.setAllCaps(false);b.setTextSize(13);
        b.setTextColor(WHITE);
        b.setBackgroundColor(PANEL);
        b.setMinHeight(dp(46));
        b.setMinimumHeight(dp(46));
        b.setPadding(dp(9),0,dp(9),0);
        return b;
    }
    private LinearLayout row(){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }
    private void addSpacedButton(LinearLayout row,Button b){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(47),1);
        p.leftMargin=dp(4);p.rightMargin=dp(4);
        row.addView(b,p);
    }
    private void addRow(LinearLayout container,LinearLayout child,int top){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(top);
        container.addView(child,p);
    }
    private void build(){
        FrameLayout frame=new FrameLayout(this);
        displayRoot=frame;
        frame.setBackgroundColor(BG);
        setContentView(frame);
        ScrollView sc=new ScrollView(this);
        scroller=sc;
        sc.setFillViewport(true);
        root=column();
        root.setPadding(dp(12),dp(8),dp(12),dp(24));
        sc.addView(root,new ScrollView.LayoutParams(-1,-2));
        frame.addView(sc,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout bar=row();
        topBar=bar;
        Button back=button("‹ 뒤로");
        bar.addView(back,new LinearLayout.LayoutParams(dp(75),dp(43)));
        back.setOnClickListener(v->finish());
        TextView heading=text("연세중앙교회",17,WHITE,true);
        heading.setGravity(Gravity.CENTER);
        bar.addView(heading,new LinearLayout.LayoutParams(0,dp(43),1));
        Button settings=button("⚙");
        bar.addView(settings,new LinearLayout.LayoutParams(dp(53),dp(43)));
        settings.setOnClickListener(v->{
            openingSettings=true;
            if(Build.VERSION.SDK_INT>=31){
                try{setPictureInPictureParams(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16,9)).setAutoEnterEnabled(false).build());}
                catch(Exception ignored){}
            }
            startActivity(new Intent(this,SettingsActivity.class));
        });
        root.addView(bar,new LinearLayout.LayoutParams(-1,dp(49)));

        playbackTitle=text(title,16,WHITE,true);
        playbackTitle.setPadding(dp(4),dp(5),dp(4),dp(13));
        playbackTitle.setMaxLines(2);
        root.addView(playbackTitle,new LinearLayout.LayoutParams(-1,-2));

        FrameLayout area=new FrameLayout(this);
        videoFrame=area;
        area.setBackgroundColor(Color.BLACK);
        video=new VideoView(this);
        video.setKeepScreenOn(true);
        // Render media in a stable top-level layer. The scrollable phone UI is
        // hidden in PiP, while video retains its SurfaceView and fills PiP.
        frame.addView(video,new FrameLayout.LayoutParams(-1,dp(220)));
        area.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,oright,obottom)->positionVideo());
        if(Build.VERSION.SDK_INT>=23)sc.setOnScrollChangeListener((v,x,y,oldX,oldY)->positionVideo());
        int width=getResources().getDisplayMetrics().widthPixels-dp(24);
        int height=getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE
            ?Math.min(dp(390),getResources().getDisplayMetrics().heightPixels-dp(105))
            :(width*9/16);
        if(height<dp(160))height=dp(160);
        originalVideoHeight=height;
        root.addView(area,new LinearLayout.LayoutParams(-1,height));
        MediaController mediaController=new MediaController(this);
        nativeController=mediaController;
        mediaController.setAnchorView(video);
        video.setMediaController(mediaController);
        video.setOnClickListener(v->mediaController.show(4000));
        area.post(this::positionVideo);

        status=text("영상 연결 중…",13,SOFT,false);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0,dp(12),0,dp(12));
        root.addView(status,new LinearLayout.LayoutParams(-1,-2));

        LinearLayout playbackControls=row();
        playbackActions=playbackControls;
        Button toggle=button("⏯ 재생/정지");
        toggle.setOnClickListener(v->{
            if(!prepared)return;
            if(video.isPlaying())video.pause();else video.start();
        });
        addSpacedButton(playbackControls,toggle);
        Button pip=button("▣ 작은창");
        pip.setOnClickListener(v->enterPip());
        if(AppSettings.enabled(this,AppSettings.PIP_BUTTON))addSpacedButton(playbackControls,pip);
        if(!live){
            Button rewind=button("↶ 10초");
            rewind.setOnClickListener(v->video.seekTo(Math.max(0,video.getCurrentPosition()-10000)));
            addSpacedButton(playbackControls,rewind);
        }
        addRow(root,playbackControls,4);

        LinearLayout mainControls=row();
        recorderActions=mainControls;
        recordVideo=button(RecordingService.activeNow&&!RecordingService.recordingAudioNow?
            "■ 영상 종료":"● 영상 녹화");
        recordVideo.setTextColor(Color.rgb(255,175,175));
        recordVideo.setOnClickListener(v->toggleRecord(false));
        if(AppSettings.enabled(this,AppSettings.VIDEO_RECORD))
            addSpacedButton(mainControls,recordVideo);
        recordAudio=button(RecordingService.activeNow&&RecordingService.recordingAudioNow?
            "■ 음성 종료":"♪ 음성 녹음");
        recordAudio.setTextColor(Color.rgb(162,224,253));
        recordAudio.setOnClickListener(v->toggleRecord(true));
        if(AppSettings.enabled(this,AppSettings.AUDIO_RECORD))
            addSpacedButton(mainControls,recordAudio);
        addRow(root,mainControls,8);

        LinearLayout other=row();
        additionalActions=other;
        Button background=button("♫ 음성만 듣기");
        audioOnlyButton=background;
        background.setOnClickListener(v->toggleAudio());
        addSpacedButton(other,background);
        Button rotate=button("↕ 화면 회전");
        rotate.setOnClickListener(v->AppSettings.switchOrientation(this));
        addSpacedButton(other,rotate);
        addRow(root,other,8);

        Button original=button("원본 TV 플레이어로 재생");
        originalFallback=original;
        original.setOnClickListener(v->openOriginalPlayer());
        LinearLayout.LayoutParams fallback=new LinearLayout.LayoutParams(-1,dp(43));
        fallback.topMargin=dp(15);
        root.addView(original,fallback);
        TextView tip=text("녹화는 영상 화면과 별도로 실행돼요. 중지 후 MP4/M4A 파일 처리가 끝날 때까지 알림을 확인해 주세요.",12,SOFT,false);
        hintView=tip;
        tip.setPadding(dp(7),dp(12),dp(7),0);
        root.addView(tip);
        if("off".equals(AppSettings.autoRecord(this))==false && live && uri.startsWith("http")){
            handler.postDelayed(()->{
                if(isFinishing()||RecordingService.activeNow)return;
                String mode=AppSettings.autoRecord(this);
                if("audio".equals(mode))startRecord(true);
                else if("video".equals(mode))startRecord(false);
            },1700);
        }
    }
    /** Position the continuously mounted video surface over its phone layout slot. */
    private void positionVideo(){
        if(inPip || displayRoot==null || videoFrame==null || video==null)return;
        if(videoFrame.getWidth()<=0 || videoFrame.getHeight()<=0)return;
        int[] framePos=new int[2],areaPos=new int[2];
        displayRoot.getLocationInWindow(framePos);
        videoFrame.getLocationInWindow(areaPos);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(
            videoFrame.getWidth(),videoFrame.getHeight());
        lp.leftMargin=areaPos[0]-framePos[0];
        lp.topMargin=areaPos[1]-framePos[1];
        video.setLayoutParams(lp);
    }

    private void startVideo(){
        if(!uri.startsWith("http://")&&!uri.startsWith("https://")){
            status.setText("영상 주소가 없습니다. 원본 플레이어로 시도해 주세요.");
            return;
        }
        try{
            video.setVideoURI(Uri.parse(uri));
            video.setOnPreparedListener(mp->{
                prepared=true;
                status.setText(live?"● 라이브 재생 중":"재생 준비 완료");
                mp.setOnVideoSizeChangedListener((player,w,h)->{
                    if(w>0 && h>0 && !isInPictureInPictureMode()){
                        // VideoView fits inside the 16:9 container without cropping.
                    }
                });
                if(pausedPosition>0){video.seekTo(pausedPosition);pausedPosition=0;}
                video.start();
            });
            video.setOnErrorListener((mp,what,extra)->{
                prepared=false;
                status.setText("재생할 수 없습니다. 원본 TV 플레이어를 이용해 주세요.");
                return true;
            });
        }catch(Exception e){status.setText("영상 재생 오류: "+e.getMessage());}
    }
    private void openOriginalPlayer(){
        try{
            Intent original=new Intent(this,Class.forName(
                "yonsei_church.yonsei.tv.view.playback.activity.PlaybackActivity"));
            original.putExtras(getIntent());
            startActivity(original);
        }catch(Exception e){Toast.makeText(this,"원본 플레이어 열기 실패",Toast.LENGTH_SHORT).show();}
    }
    private boolean canRecord(boolean voice){
        if(!AppSettings.enabled(this,voice?AppSettings.AUDIO_RECORD:AppSettings.VIDEO_RECORD)){
            toast("설정에서 해당 녹화 기능이 꺼져 있습니다");return false;
        }
        if(!AppSettings.wifiAllowed(this)){
            toast("Wi-Fi 전용 녹화가 켜져 있습니다");return false;
        }
        if(!uri.startsWith("http")){toast("영상 주소를 가져오지 못했습니다");return false;}
        return true;
    }
    private void startRecord(boolean voice){
        if(!canRecord(voice))return;
        Intent intent=new Intent(this,RecordingService.class);
        intent.setAction(RecordingService.ACTION_START);
        intent.putExtra(RecordingService.EXTRA_URL,uri);
        intent.putExtra(RecordingService.EXTRA_MODE,
            voice?RecordingService.MODE_AUDIO:"video");
        try{
            if(Build.VERSION.SDK_INT>=26)startForegroundService(intent);
            else startService(intent);
            toast(voice?"M4A 녹음을 시작합니다":"영상 녹화를 시작합니다");
            if(voice)recordAudio.setText("■ 음성 종료");
            else recordVideo.setText("■ 영상 종료");
        }catch(Exception e){toast("녹화 오류: "+e.getMessage());}
    }
    private void toggleRecord(boolean voice){
        if(RecordingService.activeNow){
            if(RecordingService.recordingAudioNow!=voice){
                toast("진행 중인 녹화를 먼저 종료해 주세요");return;
            }
            Intent stop=new Intent(this,RecordingService.class);
            stop.setAction(RecordingService.ACTION_STOP);
            startService(stop);
            toast("녹화 종료 요청 · 파일 저장 중");
            if(voice)recordAudio.setText("♪ 음성 녹음");
            else recordVideo.setText("● 영상 녹화");
            return;
        }
        startRecord(voice);
    }
    private void toggleAudio(){
        if(audioOnly){
            audioOnly=false;stopBackgroundAudio();
            if(audioOnlyButton!=null)audioOnlyButton.setText("♫ 음성만 듣기");
            video.seekTo(pausedPosition);video.start();
            status.setText("영상 재생 중");return;
        }
        if(!AppSettings.enabled(this,AppSettings.BACKGROUND_AUDIO)){
            toast("설정에서 화면 꺼짐 음성 재생이 꺼져 있습니다");return;
        }
        audioOnly=true;
        if(audioOnlyButton!=null)audioOnlyButton.setText("■ 음성만 종료");
        pausedPosition=video.getCurrentPosition();
        video.pause();
        startBackgroundAudio(pausedPosition);
        status.setText("음성만 재생 중 · 화면을 잠가도 됩니다");
    }
    private void startBackgroundAudio(int position){
        if(!uri.startsWith("http"))return;
        Intent intent=new Intent(this,BackgroundAudioService.class);
        intent.setAction(BackgroundAudioService.ACTION_PLAY);
        intent.putExtra(BackgroundAudioService.EXTRA_URL,uri);
        intent.putExtra(BackgroundAudioService.EXTRA_POSITION,position);
        if(Build.VERSION.SDK_INT>=26)startForegroundService(intent);
        else startService(intent);
        resumeFromAudio=true;
    }
    private void stopBackgroundAudio(){
        if(!resumeFromAudio)return;
        Intent stop=new Intent(this,BackgroundAudioService.class);
        stop.setAction(BackgroundAudioService.ACTION_STOP);
        startService(stop);resumeFromAudio=false;
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    private void enterPip(){
        if(Build.VERSION.SDK_INT<26||!AppSettings.enabled(this,AppSettings.PIP_BUTTON))return;
        try{
            boolean success=enterPictureInPictureMode(new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16,9)).build());
            if(!success)toast("작은창을 열지 못했습니다");
        }catch(Exception e){toast("작은창 설정을 확인해 주세요");}
    }
    @Override protected void onUserLeaveHint(){
        super.onUserLeaveHint();
        if(openingSettings){openingSettings=false;return;}
        if(AppSettings.enabled(this,AppSettings.PIP_HOME))pipTransition=true;
        if(Build.VERSION.SDK_INT>=26&&Build.VERSION.SDK_INT<31 &&
            AppSettings.enabled(this,AppSettings.PIP_HOME)){
            try{enterPictureInPictureMode(new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16,9)).build());}
            catch(Exception ignored){}
        }
    }
    @Override public void onPictureInPictureModeChanged(boolean pip,Configuration conf){
        super.onPictureInPictureModeChanged(pip,conf);
        inPip=pip;
        pipTransition=false;
        if(nativeController!=null)nativeController.hide();
        if(scroller!=null)scroller.setVisibility(pip?View.GONE:View.VISIBLE);
        syncOptionalControls();
        if(video!=null){
            if(pip) {
                FrameLayout.LayoutParams full=new FrameLayout.LayoutParams(-1,-1);
                full.gravity=Gravity.FILL;
                video.setLayoutParams(full);
            }else{
                if(scroller!=null)scroller.post(this::positionVideo);
                else positionVideo();
            }
        }
    }
    /** The SHOW_CONTROLS setting must affect the actual mobile player. */
    private void syncOptionalControls(){
        boolean show=AppSettings.enabled(this,AppSettings.SHOW_CONTROLS)&&!inPip;
        int display=show?View.VISIBLE:View.GONE;
        if(playbackActions!=null)playbackActions.setVisibility(display);
        if(recorderActions!=null)recorderActions.setVisibility(display);
        if(additionalActions!=null)additionalActions.setVisibility(display);
        if(originalFallback!=null)originalFallback.setVisibility(display);
        // The video itself and the settings button remain reachable.
        if(audioOnlyButton!=null && show){
            audioOnlyButton.setEnabled(AppSettings.enabled(this,AppSettings.BACKGROUND_AUDIO));
        }
    }

    @Override public void onResume(){
        super.onResume();
        appPaused=false;
        openingSettings=false;
        pipTransition=false;
        AppSettings.applyOrientation(this);
        syncOptionalControls();
        if(recordVideo!=null)recordVideo.setText(
            RecordingService.activeNow&&!RecordingService.recordingAudioNow?
            "■ 영상 종료":"● 영상 녹화");
        if(recordAudio!=null)recordAudio.setText(
            RecordingService.activeNow&&RecordingService.recordingAudioNow?
            "■ 음성 종료":"♪ 음성 녹음");
        if(Build.VERSION.SDK_INT>=31){
            try{setPictureInPictureParams(new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16,9))
                .setAutoEnterEnabled(AppSettings.enabled(this,AppSettings.PIP_HOME)).build());
            }catch(Exception ignored){}
        }
        if(resumeFromAudio&&!audioOnly){
            stopBackgroundAudio();
            video.seekTo(pausedPosition);
            video.start();
        }
    }
    @Override public void onPause(){
        appPaused=true;
        if(!pipTransition && !inPip && !(Build.VERSION.SDK_INT>=26&&isInPictureInPictureMode())){
            if(!audioOnly && AppSettings.enabled(this,AppSettings.BACKGROUND_AUDIO)
                    && video!=null && video.isPlaying()){
                pausedPosition=video.getCurrentPosition();
                video.pause();
                try{startBackgroundAudio(pausedPosition);}catch(Exception ignored){}
            }else if(video!=null && video.isPlaying())video.pause();
        }
        if(!AppSettings.enabled(this,AppSettings.BACKGROUND_RECORD)&&RecordingService.activeNow){
            Intent stop=new Intent(this,RecordingService.class);
            stop.setAction(RecordingService.ACTION_STOP);
            startService(stop);
        }
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(video!=null && !live)out.putInt("last_video_position",Math.max(0,video.getCurrentPosition()));
        super.onSaveInstanceState(out);
    }
    @Override public void onConfigurationChanged(Configuration next){
        super.onConfigurationChanged(next);
        if(videoFrame!=null && !inPip){
            int w=getResources().getDisplayMetrics().widthPixels-dp(24);
            int h=next.orientation==Configuration.ORIENTATION_LANDSCAPE
                ?Math.min(dp(390),getResources().getDisplayMetrics().heightPixels-dp(105))
                :(w*9/16);
            originalVideoHeight=Math.max(dp(160),h);
            ViewGroup.LayoutParams params=videoFrame.getLayoutParams();
            params.height=originalVideoHeight;
            videoFrame.setLayoutParams(params);
            videoFrame.post(this::positionVideo);
        }
    }

    @Override public void onDestroy(){
        stopBackgroundAudio();
        if(video!=null)video.stopPlayback();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
