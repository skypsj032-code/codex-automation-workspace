package com.church.recordmod;

import android.content.Context;
import android.util.Log;
import com.church.logosbox.wear.RecordingLink;
import com.google.android.gms.wearable.PutDataMapRequest;
import com.google.android.gms.wearable.Wearable;

final class WearCaptureSync {
    private static long lastIssued;
    private WearCaptureSync() {}

    static synchronized void publish(Context context) {
        try {
            PutDataMapRequest state = PutDataMapRequest.create(RecordingLink.CAPTURE_STATE_PATH);
            state.getDataMap().putBoolean(RecordingLink.CAPTURE_ACTIVE,
                RecordingService.activeNow && RecordingService.recordingAudioNow);
            lastIssued = Math.max(System.currentTimeMillis(), lastIssued + 1);
            state.getDataMap().putLong(RecordingLink.CAPTURE_UPDATED, lastIssued);
            Wearable.getDataClient(context).putDataItem(state.asPutDataRequest().setUrgent())
                .addOnFailureListener(error -> Log.d("LogosBoxWear", "Could not sync recording state", error));
        } catch (RuntimeException error) {
            Log.d("LogosBoxWear", "Wear Data Layer unavailable", error);
        }
    }
}
