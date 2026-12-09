package com.church.recordmod;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * One navigation motion contract for all Logosbox screens.
 * In-page tab transitions are handled by MobileHomeActivity's two-scroll
 * cross-slide; Activity navigation uses a short horizontal slide.
 * Playback drags move the existing container through PlaybackDragMotion.
 */
public final class LogosMotion {
    private LogosMotion(){}
    public static void start(Activity activity,Intent intent){
        start(activity,intent,true);
    }
    static void start(Activity activity,Intent intent,boolean animate){
        if(activity instanceof MobileHomeActivity && intent.getComponent()!=null&&
            activity.getPackageName().equals(intent.getComponent().getPackageName()))
            ((MobileHomeActivity)activity).prepareInternalNavigation();
        android.util.Log.i("LogosboxMotion",(animate?"ACTIVITY_FADE ":"ACTIVITY_INSTANT ")+activity.getClass().getSimpleName()+
            " -> "+(intent.getComponent()==null?"external":intent.getComponent().getShortClassName()));
        activity.startActivity(intent);
        if(animate)forward(activity);
        else activity.overridePendingTransition(0,0);
    }
    private static int anim(Activity activity,String name){
        return activity.getResources().getIdentifier(name,"anim",activity.getPackageName());
    }
    private static void slide(Activity activity,int enter,int exit){
        if(enter!=0&&exit!=0)
            activity.overridePendingTransition(enter,exit);
        else{
            activity.overridePendingTransition(android.R.anim.fade_in,android.R.anim.fade_out);
        }
    }
    public static void forward(Activity activity){
        if(activity==null)return;
        slide(activity,
            anim(activity,"logos_activity_open_enter"),
            anim(activity,"logos_activity_open_exit"));
    }
    public static void back(Activity activity){
        if(activity==null)return;
        slide(activity,
            anim(activity,"logos_activity_close_enter"),
            anim(activity,"logos_activity_close_exit"));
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
            .setDuration(220)
            .start();
    }
}