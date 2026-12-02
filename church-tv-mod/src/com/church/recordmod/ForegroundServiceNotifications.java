package com.church.recordmod;

import android.app.Notification;
import android.app.Service;
import android.content.pm.ServiceInfo;
import android.os.Build;

/** Typed {@link Service#startForeground} matching manifest {@code foregroundServiceType} (API 29+). */
final class ForegroundServiceNotifications {
    static final int TYPE_MEDIA_PLAYBACK = 0x00000002;
    static final int TYPE_DATA_SYNC = 0x00000001;
    /** {@link ServiceInfo#FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING} (API 34). */
    static final int TYPE_MEDIA_PROCESSING = 0x00002000;

    private ForegroundServiceNotifications() {}

    static void promote(Service service, int id, Notification notification, int type) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            service.startForeground(id, notification, type);
        } else {
            service.startForeground(id, notification);
        }
    }
}