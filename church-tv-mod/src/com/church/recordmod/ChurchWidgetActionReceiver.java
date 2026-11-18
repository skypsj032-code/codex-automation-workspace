package com.church.recordmod;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Non-exported receiver for authenticated home-widget PendingIntent clicks.
 * The exported AppWidgetProvider itself only handles system widget updates.
 */
public final class ChurchWidgetActionReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null)return;
        String action=intent.getAction();
        if(ChurchQuickWidget.ACTION_VIDEO.equals(action)||
           ChurchQuickWidget.ACTION_AUDIO.equals(action)||
           ChurchQuickWidget.ACTION_STOP.equals(action)||
           ChurchQuickWidget.ACTION_REFRESH.equals(action)){
            ChurchQuickWidget.handleQuickAction(context,intent);
        }
    }
}
