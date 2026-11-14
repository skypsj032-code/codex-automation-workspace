package com.church.recordmod;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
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
    public static final String THEME_MODE="appearance_theme";
    public static int CANVAS,SURFACE,INK,SECONDARY,TERTIARY,SEPARATOR,ACCENT,SOFT_RED,GREEN;
    public static int CONTROL,CONTROL_BORDER,VIDEO_BACKGROUND,VIDEO_TEXT,AUDIO_BACKGROUND,AUDIO_TEXT;
    private static boolean darkMode;
    static { usePalette(false); }
    private AppleStyle(){}
    private static void usePalette(boolean dark){
        ThemePalette p=ThemePalette.forDark(dark);
        CANVAS=p.canvas;SURFACE=p.surface;INK=p.ink;SECONDARY=p.secondary;
        TERTIARY=p.tertiary;SEPARATOR=p.separator;ACCENT=p.accent;
        SOFT_RED=p.softRed;GREEN=p.green;CONTROL=p.control;CONTROL_BORDER=p.controlBorder;
        VIDEO_BACKGROUND=p.videoBackground;VIDEO_TEXT=p.videoText;
        AUDIO_BACKGROUND=p.audioBackground;AUDIO_TEXT=p.audioText;darkMode=dark;
    }
    public static boolean usesDarkMode(Context c){
        boolean systemNight=(c.getResources().getConfiguration().uiMode &
            Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        return ThemePolicy.resolveDark(AppSettings.get(c,THEME_MODE,"system"),systemNight);
    }
    /** Call before super.onCreate so dialogs use the same light/dark theme. */
    public static boolean prepare(Activity activity){
        boolean dark=usesDarkMode(activity);
        activity.setTheme(dark?android.R.style.Theme_Material_NoActionBar:
            android.R.style.Theme_Material_Light_NoActionBar);
        usePalette(dark);
        return dark;
    }
    /** Refresh a previously visible screen after a theme choice elsewhere. */
    public static boolean refreshIfChanged(Activity activity,boolean renderedDark){
        if(usesDarkMode(activity)==renderedDark)return false;
        activity.recreate();return true;
    }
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
        syncSystemSplash(activity);
        activity.getWindow().setStatusBarColor(Build.VERSION.SDK_INT<23?0xff20232b:CANVAS);
        activity.getWindow().setNavigationBarColor(Build.VERSION.SDK_INT<26?0xff20232b:SURFACE);
        if(Build.VERSION.SDK_INT>=23){
            View decor=activity.getWindow().getDecorView();
            int flags=decor.getSystemUiVisibility();
            if(darkMode)flags&=~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags|=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if(Build.VERSION.SDK_INT>=26){
                if(darkMode)flags&=~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                else flags|=View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }
    /** Keep the next Android 12+ starting window aligned with the saved choice. */
    private static void syncSystemSplash(Activity activity){
        if(Build.VERSION.SDK_INT<31)return;
        String mode=AppSettings.get(activity,THEME_MODE,"system");
        String style=SplashAppearance.systemTheme(mode);
        int id=activity.getResources().getIdentifier(style,"style",activity.getPackageName());
        if(id==0)return;
        try{activity.getSplashScreen().setSplashScreenTheme(id);}
        catch(RuntimeException error){android.util.Log.w("LogosboxSplash","Could not update starting theme",error);}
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
        GradientDrawable shape=rounded(c,primary?ThemePalette.BRAND:CONTROL,12);
        if(!primary)shape.setStroke(dp(c,1),CONTROL_BORDER);
        return new RippleDrawable(ColorStateList.valueOf(
            primary||darkMode?Color.argb(46,255,255,255):Color.argb(24,20,45,75)),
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
        button.setStateListAnimator(null);
        button.setElevation(0);
        return button;
    }
    public static void accent(Button b,boolean primary){
        Context c=b.getContext();
        b.setTextColor(buttonText(primary));
        b.setBackground(buttonBackground(c,primary));
        b.setStateListAnimator(null);
        b.setElevation(0);
    }
    /** Colored controls make sound and video recording easy to tell apart. */
    public static void recordingAction(Button button,boolean audio){
        Context c=button.getContext();
        int background=audio?AUDIO_BACKGROUND:VIDEO_BACKGROUND;
        int text=audio?AUDIO_TEXT:VIDEO_TEXT;
        GradientDrawable shape=rounded(c,background,12);
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(
            darkMode?Color.argb(45,255,255,255):Color.argb(28,20,45,75)),shape,null));
        button.setTextColor(new ColorStateList(
            new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{TERTIARY,text}));
        button.setStateListAnimator(null);
        button.setElevation(0);
    }
    public static ColorStateList switchThumb(){
        return new ColorStateList(
            new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
            new int[]{Color.WHITE,Color.WHITE});
    }
    public static ColorStateList switchTrack(){
        return new ColorStateList(
            new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},
            new int[]{ThemePalette.BRAND,darkMode?Color.rgb(92,101,115):Color.rgb(198,198,203)});
    }
}

