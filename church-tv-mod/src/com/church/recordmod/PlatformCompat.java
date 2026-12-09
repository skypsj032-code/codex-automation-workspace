package com.church.recordmod;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

/** Keeps the original church-TV libraries working when the app targets Android 16. */
final class PlatformCompat {
    private PlatformCompat() {}

    static Intent registerSystemReceiver(Context context, BroadcastReceiver receiver, IntentFilter filter) {
        if (Build.VERSION.SDK_INT >= 33)
            return context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        return context.registerReceiver(receiver, filter);
    }

    static PendingIntent broadcast(Context context, int request, Intent intent, int flags) {
        return PendingIntent.getBroadcast(context, request, intent, immutable(flags));
    }

    static PendingIntent activity(Context context, int request, Intent intent, int flags) {
        return PendingIntent.getActivity(context, request, intent, immutable(flags));
    }

    private static int immutable(int flags) {
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }
}
