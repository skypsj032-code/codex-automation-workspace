package com.church.recordmod;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Samsung/Android 13+ PiP close shortcut: end audio and close the player task. */
public final class PipCloseReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        PlaybackSessionService.command(context,PlaybackSessionService.ACTION_STOP);
        MobilePlayerActivity.closeFromPip();
        MobileHomeActivity.closeMiniPipFromAction();
    }
}
