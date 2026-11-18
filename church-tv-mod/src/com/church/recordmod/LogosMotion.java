package com.church.recordmod;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * One navigation motion contract for all Logosbox screens.
 * In-page tab transitions are handled by MobileHomeActivity's two-scroll
 * cross-slide; Activity navigation uses a subtle system cross-fade.
 * Playback drags move the existing container through PlaybackDragMotion.
 */
public final class LogosMotion {
    private LogosMotion(){}
    public static void start(Activity activity,Intent intent){
        start(activity,intent,true);
    }
    static void start(Activity activity,Intent intent,boolean fade){
        if(activity instanceof MobileHomeActivity && intent.getComponent()!=null&&
            activity.getPackageName().equals(intent.getComponent().getPackageName()))
            ((MobileHomeActivity)activity).prepareInternalNavigation();
        android.util.Log.i("LogosboxMotion",(fade?"ACTIVITY_FADE ":"ACTIVITY_OPEN ")+activity.getClass().getSimpleName()+
            " -> "+(intent.getComponent()==null?"external":intent.getComponent().getShortClassName()));
        activity.startActivity(intent);
        if(fade)forward(activity);
        else activity.overridePendingTransition(0,0);
    }
    public static void forward(Activity activity){
        // Built-in native resources avoid device-dependent emoji icon fades
        // and remain compatible with Android 11 (Galaxy S20) and 13+.
        if(activity!=null)
            activity.overridePendingTransition(android.R.anim.fade_in,
                android.R.anim.fade_out);
    }
    public static void back(Activity activity){
        if(activity!=null)
            activity.overridePendingTransition(android.R.anim.fade_in,
                android.R.anim.fade_out);
    }
    public static void reveal(View view){
        if(view==null)return;
        view.animate().cancel();
        // Keep content visible when live/network results arrive; zero alpha
        // caused a fully blank page during otherwise normal navigation.
        view.setAlpha(1f);
        view.setTranslationY(8f*view.getResources().getDisplayMetrics().density);
        view.animate().translationY(0f)
            .setInterpolator(new DecelerateInterpolator(1.3f))
            .setDuration(235)
            .start();
    }
}
