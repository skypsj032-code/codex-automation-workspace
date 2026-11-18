package com.church.logosbox.wear;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import androidx.core.app.NotificationCompat;
import androidx.wear.ongoing.OngoingActivity;
import com.google.android.gms.wearable.DataClient;
import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import com.google.android.gms.wearable.DataItem;
import com.google.android.gms.wearable.DataMap;
import com.google.android.gms.wearable.DataMapItem;
import com.google.android.gms.wearable.Wearable;
import com.google.android.gms.wearable.WearableListenerService;

public final class CaptureStateService extends WearableListenerService {
    private static final String CHANNEL = "phone_capture";
    private static final int NOTIFICATION_ID = 808;
    private static long latestUpdate;

    @Override public void onDataChanged(DataEventBuffer events) {
        for (DataEvent event : events) {
            if (event.getType() == DataEvent.TYPE_CHANGED) applyItem(this, event.getDataItem());
        }
    }

    static void refresh(Context context) {
        Context app = context.getApplicationContext();
        Uri path = new Uri.Builder().scheme("wear").path(RecordingLink.CAPTURE_STATE_PATH).build();
        Wearable.getDataClient(app).getDataItems(path, DataClient.FILTER_LITERAL)
            .addOnSuccessListener(items -> {
                try {
                    for (DataItem item : items) applyItem(app, item);
                } finally {
                    items.release();
                }
            });
    }

    private static void applyItem(Context context, DataItem item) {
        if (!RecordingLink.CAPTURE_STATE_PATH.equals(item.getUri().getPath())) return;
        DataMap state = DataMapItem.fromDataItem(item).getDataMap();
        showState(context, state.getBoolean(RecordingLink.CAPTURE_ACTIVE),
            state.getLong(RecordingLink.CAPTURE_UPDATED));
    }

    @SuppressLint("MissingPermission")
    static synchronized void showState(Context context, boolean active, long updated) {
        if (updated <= 0 || updated < latestUpdate) return;
        latestUpdate = updated;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        long remaining = RecordingLink.CAPTURE_STATE_TTL_MS - Math.max(0, System.currentTimeMillis() - updated);
        if (!active || remaining <= 0) {
            manager.cancel(NOTIFICATION_ID);
            return;
        }
        if (!manager.areNotificationsEnabled()) return;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "휴대폰 녹음 상태",
            NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent(context, WearMainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(WearMainActivity.PANEL_EXTRA, WearMainActivity.PANEL_RECORDING);
        PendingIntent touch = PendingIntent.getActivity(context, NOTIFICATION_ID, open, PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_recording_status)
            .setContentTitle("휴대폰 녹음 진행 중")
            .setContentText("눌러서 녹음을 제어해요")
            .setContentIntent(touch)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setLocalOnly(true)
            .setShowWhen(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // ponytail: Drop a stale icon if the phone stops reporting without a final update.
            .setTimeoutAfter(remaining);
        new OngoingActivity.Builder(context, NOTIFICATION_ID, notification)
            .setStaticIcon(R.drawable.ic_recording_status)
            .setTouchIntent(touch)
            .build().apply(context);
        manager.notify(NOTIFICATION_ID, notification.build());
    }
}
