package com.church.logosbox.wear;

import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.RemoteException;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.wear.watchface.complications.data.ComplicationData;
import androidx.wear.watchface.complications.data.ComplicationType;
import androidx.wear.watchface.complications.data.MonochromaticImage;
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData;
import androidx.wear.watchface.complications.data.PlainComplicationText;
import androidx.wear.watchface.complications.data.ShortTextComplicationData;
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService;
import androidx.wear.watchface.complications.datasource.ComplicationRequest;

public final class RecordingComplicationService extends ComplicationDataSourceService {
    @Override public void onComplicationRequest(@NonNull ComplicationRequest request,
            @NonNull ComplicationRequestListener listener) {
        Intent openRecording = new Intent(this, WearMainActivity.class)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(WearMainActivity.PANEL_EXTRA, WearMainActivity.PANEL_RECORDING);
        PendingIntent tap = PendingIntent.getActivity(this, 0, openRecording, PendingIntent.FLAG_IMMUTABLE);
        try {
            listener.onComplicationData(recordingShortcut(request.getComplicationType(), tap));
        } catch (RemoteException error) {
            Log.w("RecordingComplication", "Watch face disconnected", error);
        }
    }

    @Nullable @Override public ComplicationData getPreviewData(@NonNull ComplicationType type) {
        return recordingShortcut(type, null);
    }

    private ComplicationData recordingShortcut(ComplicationType type, PendingIntent tap) {
        MonochromaticImage microphone = new MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.watch_icon)).build();
        PlainComplicationText description = new PlainComplicationText.Builder(
            getString(R.string.open_recording_panel)).build();
        if (type == ComplicationType.MONOCHROMATIC_IMAGE) {
            return new MonochromaticImageComplicationData.Builder(microphone, description)
                .setTapAction(tap).build();
        }
        if (type == ComplicationType.SHORT_TEXT) {
            return new ShortTextComplicationData.Builder(new PlainComplicationText.Builder(
                getString(R.string.panel_recording)).build(), description)
                .setMonochromaticImage(microphone).setTapAction(tap).build();
        }
        return null;
    }
}
