package com.church.recordmod;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Same four primary destinations on home, live and library.
 * Icons are native Canvas drawings, not inconsistent emoji font glyphs.
 * Secondary destinations like trim/settings use an explicit back arrow.
 */
public final class LogosNavigation {
    public interface Handler {void open(String tab);}
    private static final String[] IDS={"home","live","library","more"};
    private static final String[] TITLES={"홈","라이브","보관함","더보기"};
    private LogosNavigation(){}

    public static void fill(Activity activity,LinearLayout bar,String active,Handler handler){
        bar.removeAllViews();
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(AppleStyle.SURFACE);
        int dp=AppleStyle.dp(activity,1);
        for(int i=0;i<IDS.length;i++){
            final String route=IDS[i],text=TITLES[i];
            boolean selected=route.equals(active);
            LinearLayout item=new LinearLayout(activity);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(text+" 탭");
            GradientDrawable background=AppleStyle.rounded(activity,
                selected?AppleStyle.SOFT_RED:AppleStyle.SURFACE,14);
            item.setBackground(background);
            NavIcon icon=new NavIcon(activity,i,selected);
            item.addView(icon,new LinearLayout.LayoutParams(27*dp,27*dp));
            TextView title=AppleStyle.label(activity,text,11,
                selected?AppleStyle.ACCENT:AppleStyle.SECONDARY,selected);
            title.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams t=new LinearLayout.LayoutParams(-1,20*dp);
            t.topMargin=2*dp;
            item.addView(title,t);
            if(selected){
                // The selected tab glides into emphasis without rebuilding the
                // whole Activity or jumping the content's scroll position.
                icon.setScaleX(.87f);
                icon.setScaleY(.87f);
                icon.setAlpha(.65f);
                icon.animate().scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration(205)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();
            }
            LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,59*dp,1);
            item.setOnClickListener(v->{
                if(handler!=null)handler.open(route);
                else go(activity,route);
            });
            bar.addView(item,slot);
        }
    }
    public static View create(Activity activity,String active){
        LinearLayout container=new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        View border=new View(activity);
        border.setBackgroundColor(AppleStyle.SEPARATOR);
        container.addView(border,new LinearLayout.LayoutParams(-1,AppleStyle.dp(activity,1)));
        LinearLayout tabs=new LinearLayout(activity);
        fill(activity,tabs,active,null);
        container.addView(tabs,new LinearLayout.LayoutParams(-1,AppleStyle.dp(activity,60)));
        return container;
    }
    /** Navigate within the Logosbox application task.
     *  Video/PiP activities use a separate affinity intentionally. NEW_TASK
     *  selects the existing app task instead of creating a duplicate home
     *  inside the isolated player task.
     */
    public static void go(Activity activity,String tab){
        if(activity==null)return;
        boolean library="library".equals(tab);
        if(library && activity instanceof RecordingLibraryActivity)return;
        Intent i=library?
            new Intent(activity,RecordingLibraryActivity.class):
            new Intent(activity,MobileHomeActivity.class);
        if(!library)i.putExtra("open_tab",
            "live".equals(tab)||"more".equals(tab)?tab:"home");
        // Single Logosbox task: CLEAR_TOP returns to the existing tab rather
        // than recreating the launcher/splash or opening a detached screen.
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        android.util.Log.i("LogosboxMotion","ACTIVITY_ROUTE "+tab+" from="+
            activity.getClass().getSimpleName());
        LogosMotion.start(activity,i);
        if(activity instanceof RecordingLibraryActivity ||
           activity instanceof RecordedMediaActivity)activity.finish();
    }
    /** Close a detail screen without ever abandoning the app on a root
     *  Activity launched from a widget, notification or Android task restore.
     */
    public static void backOrHome(Activity activity){
        if(activity==null)return;
        if(activity.isTaskRoot()){
            if(!(activity instanceof MobileHomeActivity)){
                go(activity,"home");
                activity.finish();
            }
        }else{
            activity.finish();
            LogosMotion.back(activity);
        }
    }
    private static final class NavIcon extends View {
        private final int kind;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        NavIcon(Activity activity,int kind,boolean selected){
            super(activity);this.kind=kind;
            color=selected?AppleStyle.ACCENT:AppleStyle.SECONDARY;
            setLayerType(View.LAYER_TYPE_SOFTWARE,null);
        }
        private void line(Canvas c,float x,float y,float x2,float y2){
            c.drawLine(x,y,x2,y2,p);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float unit=Math.min(getWidth(),getHeight())/28f;
            canvas.save();
            canvas.translate((getWidth()-28*unit)/2,(getHeight()-28*unit)/2);
            canvas.scale(unit,unit);
            p.setColor(color);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.0f);p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            if(kind==0){
                Path path=new Path();
                path.moveTo(4,13);path.lineTo(14,4);path.lineTo(24,13);
                path.lineTo(23,13);path.lineTo(23,24);path.lineTo(5,24);
                path.lineTo(5,13);
                canvas.drawPath(path,p);
                canvas.drawRect(11,17,17,24,p);
            }else if(kind==1){
                canvas.drawCircle(14,14,3,p);
                canvas.drawArc(new RectF(5,5,23,23),-55,110,false,p);
                canvas.drawArc(new RectF(5,5,23,23),125,110,false,p);
                canvas.drawArc(new RectF(1,1,27,27),-49,98,false,p);
                canvas.drawArc(new RectF(1,1,27,27),131,98,false,p);
            }else if(kind==2){
                canvas.drawRoundRect(new RectF(4,5,24,23),3,3,p);
                line(canvas,4,11,24,11);
                p.setStyle(Paint.Style.FILL);
                canvas.drawRect(11,14,17,17,p);
            }else{
                p.setStyle(Paint.Style.FILL);
                for(int n=0;n<3;n++)canvas.drawCircle(7+7*n,14,2.0f,p);
            }
            canvas.restore();
        }
    }
}
