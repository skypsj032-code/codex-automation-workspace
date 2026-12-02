package com.church.recordmod;

import android.content.Context;
import android.content.Intent;
import android.os.Build;

/** Shared {@link NotebookWorkService#request} pattern for foreground service launches. */
final class ForegroundServiceStarts {
    private ForegroundServiceStarts() {}

    static boolean launch(Context context, Intent intent) {
        try {
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent);
            else context.startService(intent);
            return true;
        } catch (IllegalStateException | SecurityException error) {
            return false;
        }
    }
}