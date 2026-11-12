package com.church.recordmod;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

/**
 * Clean, accessible, Apple-inspired Android style; NOT an iOS imitation.
 * Native Android widgets, notification controls, and accessibility remain.
 */
public final class AppleStyle {
    public static final int CANVAS=Color.rgb(247,248,250); // grouped background
    public static final int SURFACE=Color.WHITE;
    public static final int INK=Color.rgb(29,29,31);
    public static final int SECONDARY=Color.rgb(99,105,115);
    public static final int TERTIARY=Color.rgb(140,148,159);
    public static final int SEPARATOR=Color.rgb(226,230,236);
    public static final int ACCENT=Color.rgb(202,28,50); // church emblem red
    public static final int SOFT_RED=Color.rgb(255,238,241);
    public static final int GREEN=Color.rgb(36,149,97);
    private AppleStyle(){}
    public static int dp(Context c,float value){
        return (int)(value*c.getResources().getDisplayMetrics().density+0.5f);
    }
    public static GradientDrawable rounded(Context c,int color,float radiusDp){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(c,radiusDp));
        return bg;
    }
    public static GradientDrawable bordered(Context c,int color,float radiusDp){
        GradientDrawable bg=rounded(c,color,radiusDp);
        bg.setStroke(dp(c,1),SEPARATOR);
        return bg;
    }
    public static void window(Activity activity){
        activity.getWindow().setStatusBarColor(CANVAS);
        activity.getWindow().setNavigationBarColor(SURFACE);
        if(Build.VERSION.SDK_INT>=23){
            View decor=activity.getWindow().getDecorView();
            int flags=decor.getSystemUiVisibility()|View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if(Build.VERSION.SDK_INT>=26)flags|=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility(flags);
        }
    }
    public static TextView label(Context c,String title,int sp,int color,boolean bold){
        TextView text=new TextView(c);
        text.setText(title);
        text.setTextSize(sp);
        text.setTextColor(color);
        text.setIncludeFontPadding(true);
        if(bold)text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        else text.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
        return text;
    }
    private static android.graphics.drawable.Drawable buttonBackground(Context c,boolean primary){
        GradientDrawable shape=rounded(c,primary?ACCENT:SURFACE,12);
        if(!primary)shape.setStroke(dp(c,1),SEPARATOR);
        return new RippleDrawable(ColorStateList.valueOf(
            primary?Color.argb(46,255,255,255):Color.argb(18,20,30,46)),
            shape,null);
    }
    private static ColorStateList buttonText(boolean primary){
        return new ColorStateList(
            new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{primary?Color.argb(130,255,255,255):TERTIARY,primary?Color.WHITE:INK});
    }
    public static Button button(Context c,String label,boolean primary){
        Button button=new Button(c);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(buttonText(primary));
        button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        button.setMinHeight(dp(c,46));
        button.setMinimumHeight(dp(c,46));
        button.setPadding(dp(c,11),0,dp(c,11),0);
        button.setBackground(buttonBackground(c,primary));
        button.setElevation(0);
        return button;
    }
    public static void accent(Button b,boolean primary){
        Context c=b.getContext();
        b.setTextColor(buttonText(primary));
        b.setBackground(buttonBackground(c,primary));
        b.setElevation(0);
    }
    public static ColorStateList switchThumb(){
        return new ColorStateList(
            new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
            new int[]{SURFACE,SURFACE});
    }
    public static ColorStateList switchTrack(){
        return new ColorStateList(
            new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
            new int[]{ACCENT,Color.rgb(198,198,203)});
    }
}

