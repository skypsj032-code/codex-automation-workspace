package com.church.recordmod;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.util.Rational;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.lang.reflect.Field;
import java.util.List;

/** UI and lifecycle hooks for original 1.0.7 PlaybackActivity. */
public final class NativeHooks {
    private static boolean pipRequested;
    private static boolean autoAudioStarted;
    private static boolean manualAudio;
    private static boolean pausedForBackground;
    private static boolean openingSettings;
    private static String lastUrl;
    private static View controlOverlay;

    private NativeHooks() {}

    public static void install(final Activity activity) {
        AppSettings.base(activity);
        // Add controls to decor, not android.R.id.content: original Fragment
        // replaces the latter asynchronously and removes children attached there.
        View decor=activity.getWindow().getDecorView();
        if(!(decor instanceof FrameLayout))return;
        FrameLayout root=(FrameLayout)decor;
        final LinearLayout controls=new LinearLayout(activity);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setBackgroundColor(Color.argb(205,0,0,0));
        controls.setPadding(dp(activity,3),dp(activity,3),dp(activity,3),dp(activity,3));
        FrameLayout.LayoutParams params=new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP|Gravity.RIGHT);
        params.topMargin=dp(activity,40);
        params.rightMargin=dp(activity,6);
        root.addView(controls,params);
        controls.setElevation(dp(activity,25));
        controlOverlay=controls;
        LinearLayout first=new LinearLayout(activity);
        first.setOrientation(LinearLayout.HORIZONTAL);
        controls.addView(first);
        LinearLayout second=new LinearLayout(activity);
        second.setOrientation(LinearLayout.HORIZONTAL);
        controls.addView(second);

        Button pip=button(activity,"작은 화면");
        LogosIcons.start(pip,LogosIcons.Icon.PIP);
        pip.setOnClickListener(new View.OnClickListener(){
            @Override public void onClick(View v){enterPip(activity);}
        });
        if(AppSettings.enabled(activity,AppSettings.PIP_BUTTON)&&
             AppSettings.enabled(activity,AppSettings.SHOW_CONTROLS))first.addView(pip);

        final Button audio=button(activity,"음성만");
        LogosIcons.start(audio,LogosIcons.Icon.HEADPHONES);
        audio.setOnClickListener(new View.OnClickListener(){
            @Override public void onClick(View v){
                if(manualAudio){
                    stopAudio(activity);manualAudio=false;playGlue(activity);
                    audio.setText("음성만");
                    LogosIcons.start(audio,LogosIcons.Icon.HEADPHONES);
                    return;
                }
                String url=resolveCurrentUrl(activity);
                if(url==null){toast(activity,"영상 재생 후 눌러 주세요");return;}
                manualAudio=true;int pos=getPosition(activity);
                pauseGlue(activity);startAudio(activity,url,pos);
                audio.setText("음성종료");
                LogosIcons.start(audio,LogosIcons.Icon.STOP);
            }
        });
        if(AppSettings.enabled(activity,AppSettings.SHOW_CONTROLS))first.addView(audio);

        final Button rec=button(activity,
                RecordingService.activeNow&&!RecordingService.recordingAudioNow?
                "영상 녹화 중지":"영상 녹화");
        rec.setTextColor(Color.rgb(250,140,140));
        LogosIcons.start(rec,RecordingService.activeNow&&!RecordingService.recordingAudioNow?
            LogosIcons.Icon.STOP:LogosIcons.Icon.RECORD);
        rec.setOnClickListener(new View.OnClickListener(){
            @Override public void onClick(View v){
                if(RecordingService.activeNow) {
                    if(RecordingService.recordingAudioNow) {
                        toast(activity,"음성 녹음 중이에요. 알림창에서 먼저 중지해 주세요");
                        return;
                    }
                    stopRecording(activity);rec.setText("영상 녹화");
                    LogosIcons.start(rec,LogosIcons.Icon.RECORD);
                    return;
                }
                String url=resolveCurrentUrl(activity);
                if(url==null){toast(activity,"영상 주소를 찾지 못했어요");return;}
                if(startRecording(activity,url,false)){
                    rec.setText("영상 녹화 중지");
                    LogosIcons.start(rec,LogosIcons.Icon.STOP);
                    toast(activity,"영상 녹화 연결 요청 중 · 알림에서 상태를 확인해 주세요");
                }
            }
        });
        if(AppSettings.enabled(activity,AppSettings.SHOW_CONTROLS)&&
            AppSettings.enabled(activity,AppSettings.VIDEO_RECORD))first.addView(rec);

        final Button voice=button(activity,
                RecordingService.activeNow&&RecordingService.recordingAudioNow?
                "음성 녹음 중지":"음성 녹음");
        voice.setTextColor(Color.rgb(155,225,255));
        LogosIcons.start(voice,RecordingService.activeNow&&RecordingService.recordingAudioNow?
            LogosIcons.Icon.STOP:LogosIcons.Icon.MIC);
        voice.setOnClickListener(new View.OnClickListener(){
            @Override public void onClick(View v){
                if(RecordingService.activeNow){
                    if(!RecordingService.recordingAudioNow) {
                        toast(activity,"영상 녹화 중이에요. 알림창에서 먼저 중지해 주세요");
                        return;
                    }
                    stopRecording(activity);voice.setText("음성 녹음");
                    LogosIcons.start(voice,LogosIcons.Icon.MIC);
                    return;
                }
                String url=resolveCurrentUrl(activity);
                if(url==null){toast(activity,"방송 영상 재생 후 눌러 주세요");return;}
                if(startRecording(activity,url,true)){
                    voice.setText("음성 녹음 중지");
                    LogosIcons.start(voice,LogosIcons.Icon.STOP);
                    toast(activity,"음성 녹음 연결 요청 중 · 알림에서 상태를 확인해 주세요");
                }
            }
        });
        if(AppSettings.enabled(activity,AppSettings.SHOW_CONTROLS)&&
            AppSettings.enabled(activity,AppSettings.AUDIO_RECORD))second.addView(voice);

        Button rotate=button(activity,"세로/가로");
        rotate.setOnClickListener(new View.OnClickListener(){
            @Override public void onClick(View v){AppSettings.switchOrientation(activity);}
        });
        if(AppSettings.enabled(activity,AppSettings.SHOW_CONTROLS))second.addView(rotate);
        Button settings=button(activity,"설정");
        settings.setTextColor(Color.rgb(165,222,255));
        LogosIcons.start(settings,LogosIcons.Icon.SETTINGS);
        settings.setOnClickListener(new View.OnClickListener(){
            @Override public void onClick(View v){
                openingSettings=true;
                if(Build.VERSION.SDK_INT>=31){
                    try{activity.setPictureInPictureParams(new PictureInPictureParams.Builder()
                        .setAspectRatio(new Rational(16,9)).setAutoEnterEnabled(false).build());}
                    catch(Exception ignored){}
                }
                AppSettings.open(activity);
            }
        });
        second.addView(settings);
        if("off".equals(AppSettings.autoRecord(activity))==false){
            final String live=activity.getIntent().getStringExtra("liveUrl");
            if(live!=null && (live.startsWith("http://")||live.startsWith("https://"))) {
                controls.postDelayed(new Runnable(){
                    @Override public void run() {
                        String mode=AppSettings.autoRecord(activity);
                        if(RecordingService.activeNow || "off".equals(mode))return;
                        boolean voiceOnly="audio".equals(mode);
                        if(voiceOnly && !AppSettings.enabled(activity,AppSettings.AUDIO_RECORD))return;
                        if(!voiceOnly && !AppSettings.enabled(activity,AppSettings.VIDEO_RECORD))return;
                        if(startRecording(activity,live,voiceOnly))
                            toast(activity,"라이브 자동 녹화 연결을 요청했어요");
                    }
                },1800);
            }
        }
        controls.bringToFront();
        if(Build.VERSION.SDK_INT>=33 &&
                activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2912);
        }
    }

    private static boolean startRecording(Activity a,String url,boolean audioOnly){
        if(!AppSettings.wifiAllowed(a)){
            toast(a,"설정에서 Wi-Fi 전용 녹화가 켜져 있어요");return false;
        }
        if(audioOnly && !AppSettings.enabled(a,AppSettings.AUDIO_RECORD))return false;
        if(!audioOnly && !AppSettings.enabled(a,AppSettings.VIDEO_RECORD))return false;
        if(RecordingService.activeNow)return false;
        try {
            Intent request=new Intent(a,RecordingService.class);
            request.setAction(RecordingService.ACTION_START);
            request.putExtra(RecordingService.EXTRA_URL,url);
            request.putExtra(RecordingService.EXTRA_MODE,
                    audioOnly?RecordingService.MODE_AUDIO:"video");
            if(Build.VERSION.SDK_INT>=26)a.startForegroundService(request);
            else a.startService(request);
            return true;
        }catch(Exception ex){
            toast(a,"녹화 시작 실패: "+ex.getMessage());return false;
        }
    }

    private static void stopRecording(Activity a){
        try {
            Intent stop=new Intent(a,RecordingService.class);
            stop.setAction(RecordingService.ACTION_STOP);
            a.startService(stop);
            toast(a,"저장 파일 마무리 중 · 알림창에서 완료 확인");
        }catch(Exception ex){toast(a,"녹화 중지 실패: "+ex.getMessage());}
    }

    private static int dp(Activity a,int v) {
        return (int)(v*a.getResources().getDisplayMetrics().density+0.5f);
    }
    private static Button button(Activity a,String title) {
        Button b=new Button(a);
        b.setText(title);b.setAllCaps(false);b.setTextSize(12f);
        b.setMinHeight(0);b.setMinimumHeight(0);
        b.setPadding(dp(a,7),dp(a,3),dp(a,7),dp(a,3));
        return b;
    }
    private static void toast(Activity a,String m){Toast.makeText(a,m,Toast.LENGTH_SHORT).show();}

    public static void enterPip(Activity a) {
        if(!AppSettings.enabled(a,AppSettings.PIP_BUTTON))return;
        enterPipInternal(a);
    }
    public static void enterAutoPip(Activity a) {
        if(openingSettings){openingSettings=false;return;}
        if(!AppSettings.enabled(a,AppSettings.PIP_HOME))return;
        enterPipInternal(a);
    }
    private static void enterPipInternal(Activity a) {
        if (Build.VERSION.SDK_INT<26) return;
        if (manualAudio || resolveCurrentUrl(a)==null) return;
        try {
            pipRequested=true;
            boolean ok=a.enterPictureInPictureMode(new PictureInPictureParams.Builder()
                     .setAspectRatio(a.getResources().getConfiguration().orientation==
                    android.content.res.Configuration.ORIENTATION_PORTRAIT?
                    new Rational(16,9):new Rational(16,9)).build());
            pipRequested=ok;
            if (!ok) toast(a,"작은 화면으로 전환하지 못했어요");
        } catch(Exception e){pipRequested=false;toast(a,"작은 화면을 열지 못했어요. "+e.getClass().getSimpleName());}
    }

    public static void onAppPause(Activity a) {
        if(!AppSettings.enabled(a,AppSettings.BACKGROUND_RECORD) && RecordingService.activeNow)
            stopRecording(a);
        if(pipRequested || (Build.VERSION.SDK_INT>=26 && a.isInPictureInPictureMode())) {
            if(controlOverlay!=null)controlOverlay.setVisibility(View.GONE);
            return;
        }
        if(manualAudio)return;
        if(!AppSettings.enabled(a,AppSettings.BACKGROUND_AUDIO)){
            pauseGlue(a);
            pausedForBackground=true;
            return;
        }
        String url=resolveCurrentUrl(a);
        if(url!=null) {
            autoAudioStarted=true;
            int pos=getPosition(a);
            pauseGlue(a);
            startAudio(a,url,pos);
        }
    }
    public static void onAppResume(Activity a) {
        openingSettings=false;
        pipRequested=false;
        if(controlOverlay!=null)controlOverlay.setVisibility(View.VISIBLE);
        if(pausedForBackground){pausedForBackground=false;playGlue(a);}
        // Android 12+ uses automatic PIP when Home/gesture navigation is used.
        if(Build.VERSION.SDK_INT>=31 && !manualAudio){
            try{
                boolean portrait=a.getResources().getConfiguration().orientation==
                    android.content.res.Configuration.ORIENTATION_PORTRAIT;
                a.setPictureInPictureParams(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16,9))
                    .setAutoEnterEnabled(AppSettings.enabled(a,AppSettings.PIP_HOME)).build());
            }catch(Exception ignored){}
        }
        if(autoAudioStarted && !manualAudio) {
            stopAudio(a);
            autoAudioStarted=false;
            playGlue(a);
        }
    }
    public static void onAppDestroy(Activity a) {
        pipRequested=false;autoAudioStarted=false;manualAudio=false;pausedForBackground=false;openingSettings=false;lastUrl=null;controlOverlay=null;
    }

    private static void startAudio(Activity a,String url,int position) {
        Intent play=new Intent(a,BackgroundAudioService.class);
        play.setAction(BackgroundAudioService.ACTION_PLAY);
        play.putExtra(BackgroundAudioService.EXTRA_URL,url);
        play.putExtra(BackgroundAudioService.EXTRA_POSITION,position);
        try {
            if(Build.VERSION.SDK_INT>=26)a.startForegroundService(play);
            else a.startService(play);
        }catch(Exception e){toast(a,"오디오 시작 오류: "+e.getMessage());}
    }
    private static void stopAudio(Activity a) {
        try {
            Intent stop=new Intent(a,BackgroundAudioService.class);
            stop.setAction(BackgroundAudioService.ACTION_STOP);
            a.startService(stop);
        }catch(Exception ignored){}
    }
    private static Object invoke(Object target,String name) throws Exception {
        return target.getClass().getMethod(name).invoke(target);
    }
    private static Object deepField(Object target,String name) throws Exception {
        for(Class<?> c=target.getClass();c!=null;c=c.getSuperclass()) {
            try{
                Field f=c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(target);
            }catch(NoSuchFieldException ignored){}
        }
        return null;
    }
    private static Object findGlue(Activity a) throws Exception {
        Object fm=invoke(a,"getSupportFragmentManager");
        if(fm==null)return null;
        Object list=invoke(fm,"getFragments");
        if(!(list instanceof List))return null;
        for(Object frag:(List<?>)list) {
            if(frag!=null && frag.getClass().getName().endsWith("PlaybackVideoFragment"))
                return deepField(frag,"mTransportControlGlue");
        }
        return null;
    }
    private static void pauseGlue(Activity a) {
        try {Object g=findGlue(a);if(g!=null)invoke(g,"pause");}catch(Exception ignored){}
    }
    private static void playGlue(Activity a) {
        try {Object g=findGlue(a);if(g!=null)invoke(g,"play");}catch(Exception ignored){}
    }
    private static int getPosition(Activity a) {
        try {
            Object g=findGlue(a);if(g==null)return 0;
            Object pos=invoke(g,"getCurrentPosition");
            if(pos instanceof Number)return (int)Math.min(Integer.MAX_VALUE,
                Math.max(0L,((Number)pos).longValue()));
        }catch(Exception ignored){}
        return 0;
    }
    private static boolean valid(String s){
        return s!=null&&(s.startsWith("https://")||s.startsWith("http://"));
    }
    public static String resolveCurrentUrl(Activity a) {
        try {
            Object g=findGlue(a);
            if(g!=null){
                Object adapter=deepField(g,"mPlayerAdapter");
                if(adapter!=null) {
                    Object media=deepField(adapter,"mMediaSourceUri");
                    if(media instanceof Uri&&valid(media.toString()))return lastUrl=media.toString();
                }
            }
        }catch(Exception ignored){}
        try {
            Intent intent=a.getIntent();
            String url=intent.getStringExtra("liveUrl");
            if(!valid(url)) url=intent.getStringExtra("bannerUrl");
            if(valid(url))return lastUrl=url;
            Object video=intent.getSerializableExtra("Video");
            if(video!=null) {
                Object v=invoke(video,"getUrl");
                if(v instanceof String && valid((String)v))return lastUrl=(String)v;
            }
        }catch(Exception ignored){}
        return valid(lastUrl)?lastUrl:null;
    }
}
