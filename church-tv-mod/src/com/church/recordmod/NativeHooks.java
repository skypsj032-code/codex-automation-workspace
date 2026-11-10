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
    private static String lastUrl;

    private NativeHooks() {}

    public static void install(final Activity activity) {
        // The original activity asynchronously REPLACES android.R.id.content with
        // PlaybackVideoFragment. Attaching controls there means they are deleted.
        // Attach to the window decor instead: the fragment cannot replace that root.
        View decor = activity.getWindow().getDecorView();
        if (!(decor instanceof FrameLayout)) {
            toast(activity, "녹화 버튼을 표시할 수 없습니다.");
            return;
        }
        FrameLayout root = (FrameLayout) decor;
        LinearLayout controls = new LinearLayout(activity);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setBackgroundColor(Color.argb(195,0,0,0));
        controls.setPadding(dp(activity,3),dp(activity,3),dp(activity,3),dp(activity,3));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.RIGHT);
        // Keep controls clear of the Android status bar on landscape phones.
        params.topMargin=dp(activity,40);
        params.rightMargin=dp(activity,12);
        root.addView(controls,params);
        controls.setElevation(dp(activity,24));

        Button pip=button(activity,"▣ 작은창");
        pip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { enterPip(activity); }
        });
        controls.addView(pip);

        final Button audio=button(activity,"♫ 음성만");
        audio.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (manualAudio) {
                    stopAudio(activity);
                    manualAudio=false;
                    playGlue(activity);
                    audio.setText("♫ 음성만");
                    return;
                }
                String url=resolveCurrentUrl(activity);
                if(url==null){ toast(activity,"영상 재생 후 눌러 주세요"); return; }
                manualAudio=true;
                int position=getPosition(activity);
                pauseGlue(activity);
                startAudio(activity,url,position);
                audio.setText("■ 음성종료");
            }
        });
        controls.addView(audio);

        final Button rec=button(activity,"● 녹화");
        rec.setTextColor(Color.rgb(250,120,120));
        rec.setOnClickListener(new View.OnClickListener() {
            private boolean recording=false;
            @Override public void onClick(View v) {
                if (recording) {
                    Intent stop=new Intent(activity,RecordingService.class);
                    stop.setAction(RecordingService.ACTION_STOP);
                    activity.startService(stop);
                    recording=false;
                    rec.setText("● 녹화");
                    toast(activity,"녹화 중지를 요청했습니다");
                    return;
                }
                String url=resolveCurrentUrl(activity);
                if(url==null){toast(activity,"영상 주소를 찾지 못했습니다");return;}
                try {
                    Intent start=new Intent(activity,RecordingService.class);
                    start.setAction(RecordingService.ACTION_START);
                    start.putExtra(RecordingService.EXTRA_URL,url);
                    if(Build.VERSION.SDK_INT>=26) activity.startForegroundService(start);
                    else activity.startService(start);
                    recording=true;
                    rec.setText("■ 녹화종료");
                    toast(activity,"녹화 요청 완료. 알림창에서 상태를 확인하세요");
                } catch(Exception ex) {toast(activity,"녹화 시작 실패: "+ex.getMessage());}
            }
        });
        controls.addView(rec);
        controls.bringToFront();
        controls.invalidate();
        if (Build.VERSION.SDK_INT>=33 &&
                activity.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2912);
        }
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
        if (Build.VERSION.SDK_INT<26) return;
        if (manualAudio || resolveCurrentUrl(a)==null) return;
        try {
            pipRequested=true;
            boolean ok=a.enterPictureInPictureMode(new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16,9)).build());
            pipRequested=ok;
            if (!ok) toast(a,"작은창 전환이 거부됐습니다");
        } catch(Exception e){pipRequested=false;toast(a,"작은창 오류: "+e.getClass().getSimpleName());}
    }

    public static void onAppPause(Activity a) {
        if(pipRequested || (Build.VERSION.SDK_INT>=26 && a.isInPictureInPictureMode()) || manualAudio) return;
        String url=resolveCurrentUrl(a);
        if(url!=null) {
            autoAudioStarted=true;
            int pos=getPosition(a);
            pauseGlue(a);
            startAudio(a,url,pos);
        }
    }
    public static void onAppResume(Activity a) {
        pipRequested=false;
        if(autoAudioStarted && !manualAudio) {
            stopAudio(a);
            autoAudioStarted=false;
            playGlue(a);
        }
    }
    public static void onAppDestroy(Activity a) {
        pipRequested=false;autoAudioStarted=false;manualAudio=false;lastUrl=null;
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
