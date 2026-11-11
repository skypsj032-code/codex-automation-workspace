package com.church.recordmod;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.widget.RemoteViews;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Home-screen quick widget: Live, Video, Audio, Stop, Recording schedules. */
public final class ChurchQuickWidget extends AppWidgetProvider {
    public static final String ACTION_VIDEO="com.church.recordmod.WIDGET_VIDEO";
    public static final String ACTION_AUDIO="com.church.recordmod.WIDGET_AUDIO";
    public static final String ACTION_STOP="com.church.recordmod.WIDGET_STOP";
    public static final String ACTION_REFRESH="com.church.recordmod.WIDGET_REFRESH";
    // Wait time and recording duration are separate persisted preferences.
    @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){
        for(int id:ids)manager.updateAppWidget(id,views(context));
    }
    @Override public void onReceive(Context context,Intent intent){
        super.onReceive(context,intent);
        // Intentionally never execute record/pause commands here. This widget
        // provider is exported for system updates; clicks use a private receiver.
        if(intent!=null && ACTION_REFRESH.equals(intent.getAction()))
            updateAll(context);
    }

    public static void handleQuickAction(Context context,String action){
        if(action==null)return;
        if(ACTION_VIDEO.equals(action)||ACTION_AUDIO.equals(action)){
            if(!RecordingService.activeNow){
                RecordingService.showQuickCheck(context,
                    ACTION_AUDIO.equals(action)?"라이브 음성 녹음 준비 중":"라이브 영상 녹화 준비 중");
                Intent start=new Intent(context,RecordingService.class);
                start.setAction(RecordingService.ACTION_START);
                start.putExtra(RecordingService.EXTRA_MODE,
                    ACTION_AUDIO.equals(action)?RecordingService.MODE_AUDIO:"video");
                start.putExtra(RecordingService.EXTRA_RESOLVE_LIVE,true);
                // A user tapping the widget is willing to wait briefly for the official live opening.
                final int wait=AppSettings.widgetWaitMinutes(context);
                final int duration=AppSettings.widgetDuration(context);
                start.putExtra(RecordingService.EXTRA_WIDGET_DURATION_MINUTES,duration);
                start.putExtra(RecordingService.EXTRA_WAIT_LIVE,wait>0);
                // A zero-minute wait still needs ONE normal live-status check.
                // With deadline=now the original recorder would skip the check
                // altogether. Non-wait mode exits after its first API response.
                start.putExtra(RecordingService.EXTRA_WAIT_UNTIL,
                    System.currentTimeMillis()+(wait==0?30000L:wait*60000L));
                try{
                    if(Build.VERSION.SDK_INT>=26)context.startForegroundService(start);
                    else context.startService(start);
                }catch(Exception ex){
                    android.util.Log.e("ChurchWidget","Quick record start failed",ex);
                    RecordingService.showQuickCheck(context,
                        "녹화 시작 실패: "+ex.getClass().getSimpleName());
                }
            }
            updateAll(context);
        }else if(ACTION_STOP.equals(action)){
            if(RecordingService.activeNow){
                Intent stop=new Intent(context,RecordingService.class);
                stop.setAction(RecordingService.ACTION_STOP);
                try{context.startService(stop);}catch(Exception ignored){}
            }
            updateAll(context);
        }else if(ACTION_REFRESH.equals(action)){
            updateAll(context);
        }
    }

    private static int flags(){
        int f=PendingIntent.FLAG_UPDATE_CURRENT;
        if(Build.VERSION.SDK_INT>=23)f|=PendingIntent.FLAG_IMMUTABLE;
        return f;
    }
    private static PendingIntent broadcast(Context c,String action,int request){
        Intent i=new Intent(c,ChurchWidgetActionReceiver.class);
        i.setAction(action);
        return PendingIntent.getBroadcast(c,request,i,flags());
    }
    private static PendingIntent open(Context c,Class<?> activity,int request,String tab){
        Intent i=new Intent(c,activity);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if(tab!=null)i.putExtra("open_tab",tab);
        return PendingIntent.getActivity(c,request,i,flags());
    }
    private static int res(Context c,String name,String type){
        return c.getResources().getIdentifier(name,type,c.getPackageName());
    }
    private static RemoteViews views(Context c){
        RemoteViews v=new RemoteViews(c.getPackageName(),res(c,"church_quick_widget","layout"));
        v.setOnClickPendingIntent(res(c,"church_widget_live","id"),
            open(c,MobileHomeActivity.class,610,"live"));
        v.setOnClickPendingIntent(res(c,"church_widget_video","id"),
            broadcast(c,ACTION_VIDEO,611));
        v.setOnClickPendingIntent(res(c,"church_widget_audio","id"),
            broadcast(c,ACTION_AUDIO,612));
        v.setOnClickPendingIntent(res(c,"church_widget_stop","id"),
            broadcast(c,ACTION_STOP,613));
        v.setOnClickPendingIntent(res(c,"church_widget_schedules","id"),
            open(c,RecordingScheduleActivity.class,614,null));
        v.setOnClickPendingIntent(res(c,"church_widget_duration","id"),
            open(c,WidgetDurationActivity.class,616,null));
        v.setOnClickPendingIntent(res(c,"church_widget_header","id"),
            open(c,MobileHomeActivity.class,615,null));
        String status;
        if(RecordingService.activeNow){
            String state=RecordingService.publicStatus();
            status=(state==null||state.isEmpty())?
                (RecordingService.recordingAudioNow?"음성 녹음 중":"영상 녹화 중"):state;
        }else{
            List<ScheduledRecordingManager.Job> entries=ScheduledRecordingManager.list(c);
            long nearest=Long.MAX_VALUE;
            for(ScheduledRecordingManager.Job j:entries){
                long next=ScheduledRecordingManager.nextStart(j,System.currentTimeMillis());
                if(next>0&&next<nearest)nearest=next;
            }
            status=nearest==Long.MAX_VALUE?"준비됨 · 라이브 바로보기":
                "다음 예약 "+new SimpleDateFormat("MM/dd HH:mm",Locale.KOREA)
                    .format(new Date(nearest));
        }
        if(status.length()>34)status=status.substring(0,34)+"…";
        v.setTextViewText(res(c,"church_widget_status","id"),status);
        v.setTextViewText(res(c,"church_widget_duration","id"),
            "⏱ "+AppSettings.widgetDurationLabel(AppSettings.widgetDuration(c)));
        return v;
    }
    public static void updateAll(Context context){
        try{
            AppWidgetManager mgr=AppWidgetManager.getInstance(context);
            int[] ids=mgr.getAppWidgetIds(new ComponentName(context,ChurchQuickWidget.class));
            for(int id:ids)mgr.updateAppWidget(id,views(context));
        }catch(Exception ignored){}
    }
}
