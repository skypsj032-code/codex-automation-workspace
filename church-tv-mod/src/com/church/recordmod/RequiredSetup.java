package com.church.recordmod;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;

/** First-run essentials: battery exemption and notifications. */
final class RequiredSetup {
    static final String PREF_FORCE_SHOW = "setup_force_show";
    private static boolean sessionDismissed;

    private RequiredSetup() {}

    static void dismissForSession() {
        sessionDismissed = true;
    }

    static void clearSessionDismiss() {
        sessionDismissed = false;
    }

    static boolean shouldShow(Context context) {
        if (context == null) return false;
        boolean force = AppSettings.prefs(context).getBoolean(PREF_FORCE_SHOW, false);
        if (force) return true;
        if (sessionDismissed) return false;
        return !allComplete(context);
    }

    static boolean allComplete(Context context) {
        return batteryDone(context) && notificationsDone(context);
    }

    static boolean batteryDone(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        return power != null && power.isIgnoringBatteryOptimizations(context.getPackageName());
    }

    static boolean notificationsDone(Context context) {
        if (Build.VERSION.SDK_INT < 33) return true;
        return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED;
    }

}