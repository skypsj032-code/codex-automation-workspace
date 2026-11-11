package com.church.recordmod;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Android alarm delivery + reboot/time-change rearming of user's jobs. */
public final class RecordingAlarmReceiver extends BroadcastReceiver {
    public static final String ACTION_START="com.church.recordmod.SCHEDULE_START";
    public static final String ACTION_STOP="com.church.recordmod.SCHEDULE_STOP";
    public static final String ACTION_REMOVE="com.church.recordmod.SCHEDULE_REMOVE";

    @Override public void onReceive(Context context,Intent intent){
        if(intent==null)return;
        String action=intent.getAction();
        if(ACTION_START.equals(action)){
            ScheduledRecordingManager.fire(context,intent.getIntExtra("schedule_id",-1));
            return;
        }
        if(ACTION_REMOVE.equals(action)){
            ScheduledRecordingManager.delete(context,intent.getIntExtra("schedule_id",-1));
            return;
        }
        if(ACTION_STOP.equals(action)){
            ScheduledRecordingManager.stop(context,intent.getIntExtra("schedule_id",-1));
            return;
        }
        if(Intent.ACTION_BOOT_COMPLETED.equals(action) ||
           Intent.ACTION_TIME_CHANGED.equals(action) ||
           Intent.ACTION_TIMEZONE_CHANGED.equals(action) ||
           Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) ||
           "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".equals(action)){
            ScheduledRecordingManager.rescheduleAll(context);
            ChurchQuickWidget.updateAll(context);
        }
    }
}
