package com.church.recordmod;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.app.PendingIntent;
import android.app.RemoteAction;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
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

import java.lang.reflect.Method;
import java.lang.ref.WeakReference;
import java.util.Arrays;

/** Touch-friendly video screen for phone, with original TV player as fallback. */
public final class MobilePlayerActivity extends Activity {
    private static final int BG=AppleStyle.CANVAS;
    private static final int PANEL=AppleStyle.SURFACE;
    private static final int WHITE=AppleStyle.INK;
    private static final int SOFT=AppleStyle.SECONDARY;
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
    private TextView listeningOverlay;
    private static volatile WeakReference<MobilePlayerActivity> currentPlayer=
        new WeakReference<MobilePlayerActivity>(null);
    private boolean pipTransition=false;
    private int originalVideoHeight=0;
    private PersistentVideoSurface video;
    private boolean userStopped=false;
    private boolean userPaused=false;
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
    private boolean pipExitPending=false;
    private int pausedPosition=0;
    private boolean resumeFromAudio=false;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        AppleStyle.window(this);
        AppSettings.base(this);
        currentPlayer=new WeakReference<MobilePlayerActivity>(this);
        if(state!=null){
            pausedPosition=Math.max(0,state.getInt("last_video_position",0));
            audioOnly=state.getBoolean("listening_mode",false);
        }else{
            PlaybackSessionService playback=PlaybackSessionService.get();
            if(playback!=null && playback.isListeningMode())audioOnly=true;
        }
        identifyVideo();
        build();
        requestNotificationPermission();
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
        return AppleStyle.button(this,label,false);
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
        back.setOnClickListener(v->minimizeTo(new Intent(this,MobileHomeActivity.class)));
        TextView heading=text("로고스박스",17,WHITE,true);
        heading.setGravity(Gravity.CENTER);
        bar.addView(heading,new LinearLayout.LayoutParams(0,dp(43),1));
        Button settings=button("⚙");
        bar.addView(settings,new LinearLayout.LayoutParams(dp(53),dp(43)));
        settings.setOnClickListener(v->
            minimizeTo(new Intent(this,SettingsActivity.class)));
        root.addView(bar,new LinearLayout.LayoutParams(-1,dp(49)));

        playbackTitle=text(title,16,WHITE,true);
        playbackTitle.setPadding(dp(4),dp(5),dp(4),dp(13));
        playbackTitle.setMaxLines(2);
        root.addView(playbackTitle,new LinearLayout.LayoutParams(-1,-2));

        FrameLayout area=new FrameLayout(this);
        videoFrame=area;
        area.setBackgroundColor(Color.BLACK);
        listeningOverlay=text("♫ 듣기 모드\n\n영상 화면을 끄고 소리만 듣습니다\n홈 화면·잠금 화면에서도 계속 재생돼요",15,WHITE,true);
        listeningOverlay.setGravity(Gravity.CENTER);
        listeningOverlay.setBackgroundColor(Color.rgb(42,42,46));
        listeningOverlay.setVisibility(View.GONE);
        area.addView(listeningOverlay,new FrameLayout.LayoutParams(-1,-1));
        video=new PersistentVideoSurface(this);
        video.setSessionDetails(title,live);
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
            if(video.isPlaying()){
                userPaused=true;video.pause();
            }else{
                userPaused=false;video.start();
            }
            refreshPipParams();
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
        recordVideo.setTextColor(AppleStyle.ACCENT);
        recordVideo.setOnClickListener(v->toggleRecord(false));
        if(AppSettings.enabled(this,AppSettings.VIDEO_RECORD))
            addSpacedButton(mainControls,recordVideo);
        recordAudio=button(RecordingService.activeNow&&RecordingService.recordingAudioNow?
            "■ 음성 종료":"♪ 음성 녹음");
        recordAudio.setTextColor(AppleStyle.ACCENT);
        recordAudio.setOnClickListener(v->toggleRecord(true));
        if(AppSettings.enabled(this,AppSettings.AUDIO_RECORD))
            addSpacedButton(mainControls,recordAudio);
        addRow(root,mainControls,8);

        LinearLayout other=row();
        additionalActions=other;
        Button background=button("♫ 듣기 모드");
        audioOnlyButton=background;
        background.setOnClickListener(v->toggleAudio());
        addSpacedButton(other,background);
        Button rotate=button("↕ 화면 회전");
        rotate.setOnClickListener(v->AppSettings.switchOrientation(this));
        addSpacedButton(other,rotate);
        addRow(root,other,8);
        Button stopVideo=button("■ 영상 완전히 종료");
        stopVideo.setTextColor(AppleStyle.ACCENT);
        LinearLayout.LayoutParams stopParams=new LinearLayout.LayoutParams(-1,dp(47));
        stopParams.topMargin=dp(7);
        root.addView(stopVideo,stopParams);
        stopVideo.setOnClickListener(v->{
            userStopped=true;
            userPaused=true;
            PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
            finish();
        });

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
            video.setSessionDetails(title,live);
            video.setOnPreparedListener(mp->{
                prepared=true;
                PlaybackSessionService service=PlaybackSessionService.get();
                userPaused=service!=null&&service.isPausedByUser();
                status.setText(userPaused?"사용자가 일시정지함":
                    (live?"● 라이브 계속 재생 중":"영상 계속 재생 중"));
                if(audioOnly)applyListeningMode();
                else refreshPipParams();
                // PlaybackSessionService started the stream. Do not call
                // start()/seekTo() here: returning from PIP must not rewind.
            });
            video.setOnErrorListener((mp,what,extra)->{
                prepared=false;
                status.setText("연결을 다시 시도하고 있어요… 재생은 자동 복구됩니다");
                return true;
            });
            video.setOnCompletionListener(mp->{
                status.setText(live?"라이브 연결 재시도 중…":"영상 재생이 끝났습니다");
            });
            video.setVideoURI(Uri.parse(uri));
        }catch(Exception e){status.setText("영상 재생 오류: "+e.getMessage());}
    }
    private void requestNotificationPermission(){
        if(Build.VERSION.SDK_INT>=33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=
                android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},5005);
        }
    }

    private void openOriginalPlayer(){
        try{
            Intent original=new Intent(this,Class.forName(
                "yonsei_church.yonsei.tv.view.playback.activity.PlaybackActivity"));
            original.putExtras(getIntent());
            startActivity(original);
            // The user deliberately switched playback engines. Stop the
            // previous foreground player to avoid duplicate audio streams.
            PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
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
    /** Listening mode preserves the same foreground MediaPlayer and playback position. */
    private void toggleAudio(){
        if(!AppSettings.enabled(this,AppSettings.BACKGROUND_AUDIO)){
            toast("설정에서 화면 꺼짐 음성 재생이 꺼져 있습니다");return;
        }
        audioOnly=!audioOnly;
        applyListeningMode();
    }
    private void applyListeningMode(){
        if(audioOnlyButton!=null)
            audioOnlyButton.setText(audioOnly?"▶ 영상으로 돌아가기":"♫ 듣기 모드");
        if(listeningOverlay!=null)
            listeningOverlay.setVisibility(audioOnly?View.VISIBLE:View.GONE);
        if(video!=null){
            video.setKeepScreenOn(!audioOnly);
            video.setVisibility(audioOnly?View.INVISIBLE:View.VISIBLE);
            PlaybackSessionService playback=PlaybackSessionService.get();
            if(playback!=null){
                playback.setListeningMode(audioOnly);
                if(audioOnly)playback.attach(null);
                else if(video.hasSurface())playback.attach(video.getHolder());
            }
        }
        if(status!=null)status.setText(audioOnly?
            "♫ 듣기 모드 · 화면을 끄거나 다른 앱으로 이동해도 소리가 계속됩니다":
            (live?"● 라이브 영상 재생 중":"영상 화면으로 돌아왔습니다"));
        refreshPipParams();
    }
    public static void closeFromPip(){
        MobilePlayerActivity player=currentPlayer.get();
        if(player!=null)player.runOnUiThread(()->{
            player.userStopped=true;
            try{player.finishAndRemoveTask();}catch(Exception ex){player.finish();}
        });
    }
    private PendingIntent pipCommand(String action,int request){
        Intent i=new Intent(this,PlaybackSessionService.class);
        i.setAction(action);
        int flags=PendingIntent.FLAG_UPDATE_CURRENT;
        if(Build.VERSION.SDK_INT>=23)flags|=PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getService(this,request,i,flags);
    }
    private PictureInPictureParams pipParams(boolean automatic){
        PictureInPictureParams.Builder b=new PictureInPictureParams.Builder()
            .setAspectRatio(new Rational(16,9));
        RemoteAction playPause=new RemoteAction(
            Icon.createWithResource(this,android.R.drawable.ic_media_play),
            "재생·일시정지","재생·일시정지",
            pipCommand(PlaybackSessionService.ACTION_TOGGLE,9811));
        RemoteAction stop=new RemoteAction(
            Icon.createWithResource(this,android.R.drawable.ic_menu_close_clear_cancel),
            "재생 종료","재생 종료",
            pipCommand(PlaybackSessionService.ACTION_STOP,9812));
        b.setActions(Arrays.asList(playPause,stop));
        if(video!=null&&!audioOnly&&video.getWidth()>0&&video.getHeight()>0){
            int[] position=new int[2];
            video.getLocationInWindow(position);
            if(position[0]>=0&&position[1]>=0)
                b.setSourceRectHint(new Rect(position[0],position[1],
                    position[0]+video.getWidth(),position[1]+video.getHeight()));
        }
        if(Build.VERSION.SDK_INT>=31){
            b.setSeamlessResizeEnabled(true);
            b.setAutoEnterEnabled(automatic&&!audioOnly&&!userStopped&&prepared&&
                video!=null&&video.isPlaying());
        }
        if(Build.VERSION.SDK_INT>=33){
            Intent closeIntent=new Intent(this,PipCloseReceiver.class);
            closeIntent.setAction("com.church.recordmod.CLOSE_PIP");
            int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
            PendingIntent intent=PendingIntent.getBroadcast(this,9813,closeIntent,flags);
            b.setCloseAction(new RemoteAction(
                Icon.createWithResource(this,android.R.drawable.ic_menu_close_clear_cancel),
                "작은창 닫기","작은창을 닫고 재생을 종료합니다",intent));
        }
        return b.build();
    }
    private void refreshPipParams(){
        if(Build.VERSION.SDK_INT<26||userStopped)return;
        try{
            setPictureInPictureParams(pipParams(
                AppSettings.enabled(this,AppSettings.PIP_HOME)));
        }catch(Exception ignored){}
    }
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    /** Move the same, still-playing activity to PiP before opening a screen. */
    private void minimizeTo(Intent target){
        // IMPORTANT: the player owns a distinct task. Start home/settings in
        // the app's normal task, never inside the pinned player task.
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        openingSettings=target.getComponent()!=null &&
            target.getComponent().getClassName().equals(SettingsActivity.class.getName());
        boolean entered=false;
        if(Build.VERSION.SDK_INT>=26 && !audioOnly &&
                AppSettings.enabled(this,AppSettings.PIP_HOME)){
            try{
                pipTransition=true;
                // A user navigating within the app should get the same mini
                // video overlay as when leaving for any other app.
                entered=enterPictureInPictureMode(pipParams(false));
                pipTransition=entered;
            }catch(Exception ignored){pipTransition=false;}
        }
        if(!entered && !AppSettings.enabled(this,AppSettings.PIP_HOME)){
            toast("PIP가 꺼져 있어요. 영상 소리는 계속 재생됩니다");
        }else if(!entered) {
            toast("휴대폰 설정에서 PIP 허용이 필요합니다. 음성은 계속 재생됩니다");
        }
        try{startActivity(target);}
        catch(Exception e){toast("화면 이동 오류: "+e.getMessage());}
    }

    @Override public void onBackPressed(){
        if(userStopped){super.onBackPressed();return;}
        minimizeTo(new Intent(this,MobileHomeActivity.class));
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(intent==null)return;
        String was=uri;
        setIntent(intent);
        identifyVideo();
        if(!uri.equals(was)){
            userStopped=false;
            userPaused=false;
            audioOnly=false;
            applyListeningMode();
            if(playbackTitle!=null)playbackTitle.setText(title);
            startVideo();
        }else{
            PlaybackSessionService session=PlaybackSessionService.get();
            if(session!=null)userPaused=session.isPausedByUser();
        }
    }

    private void enterPip(){
        if(Build.VERSION.SDK_INT<26||!AppSettings.enabled(this,AppSettings.PIP_BUTTON))return;
        if(audioOnly){toast("듣기 모드에서는 작은창이 필요하지 않아요");return;}
        if(inPip)return;
        try{
            boolean success=enterPictureInPictureMode(pipParams(false));
            if(!success)toast("작은창을 열지 못했습니다");
        }catch(Exception e){toast("작은창 권한을 확인해 주세요");}
    }
    @Override protected void onUserLeaveHint(){
        super.onUserLeaveHint();
        if(openingSettings){openingSettings=false;return;}
        if(audioOnly||userStopped||inPip||
            (Build.VERSION.SDK_INT>=26&&isInPictureInPictureMode()))return;
        // Android 12+ uses automatic PiP for smooth gesture transitions.
        if(Build.VERSION.SDK_INT>=31){refreshPipParams();return;}
        if(Build.VERSION.SDK_INT>=26&&prepared&&video!=null&&video.isPlaying()&&
            AppSettings.enabled(this,AppSettings.PIP_HOME)){
            try{pipTransition=enterPictureInPictureMode(pipParams(false));}
            catch(Exception ignored){pipTransition=false;}
        }
    }
    @Override public void onPictureInPictureModeChanged(boolean pip,Configuration conf){
        super.onPictureInPictureModeChanged(pip,conf);
        if(inPip && !pip)pipExitPending=true;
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
        pipExitPending=false;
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
        if(audioOnly)applyListeningMode();
        else refreshPipParams();
        // No audio-only player switch on resume: the foreground stream
        // remains the same object and preserves timestamp automatically.
        PlaybackSessionService session=PlaybackSessionService.get();
        if(session!=null)userPaused=session.isPausedByUser();
    }
    @Override public void onPause(){
        appPaused=true;
        // Never pause() in a lifecycle method: a single foreground MediaPlayer
        // continues through launcher, other apps, settings and screen lock.
        // A user pause or "video end" command is the only explicit pause/stop.
        if(!AppSettings.enabled(this,AppSettings.BACKGROUND_RECORD)&&RecordingService.activeNow){
            Intent stop=new Intent(this,RecordingService.class);
            stop.setAction(RecordingService.ACTION_STOP);
            startService(stop);
        }
        super.onPause();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(video!=null && !live)out.putInt("last_video_position",Math.max(0,video.getCurrentPosition()));
        out.putBoolean("listening_mode",audioOnly);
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
        // Closing PiP is explicit exit; expanding PiP clears pipExitPending.
        if(!userStopped && isFinishing() && !isChangingConfigurations() &&
           (inPip || pipExitPending))
            PlaybackSessionService.command(this,PlaybackSessionService.ACTION_STOP);
        // Detaching the video surface must NOT destroy the foreground player.
        // The user may be in PiP or returning to the home/settings screen.
        if(video!=null)video.disposeSurface();
        if(currentPlayer.get()==this)currentPlayer.clear();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
