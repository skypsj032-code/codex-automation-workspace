package com.church.recordmod;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/**
 * Shares an audio content URI with the officially installed NotebookLM app.
 * Does not implement or impersonate Google's private upload API.
 * NotebookLM owns notebook selection, authentication and upload progress.
 */
public final class NotebookShare {
    private static final String NOTEBOOK_PACKAGE =
        "com.google.android.apps.labs.language.tailwind";

    private NotebookShare() {}

    public static boolean shareAudio(Activity activity, Uri uri,
                                     String mime, String displayName) {
        if (uri == null) {
            Toast.makeText(activity, "선택된 음성 파일이 없습니다", Toast.LENGTH_SHORT).show();
            return false;
        }
        String type = mime != null && mime.startsWith("audio/")
            ? mime : "audio/*";
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setPackage(NOTEBOOK_PACKAGE);
            send.setType(type);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newUri(activity.getContentResolver(),
                displayName == null ? "음성 파일" : displayName, uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(send);
            Toast.makeText(activity,
                "NotebookLM에서 노트북을 선택하고 업로드를 완료하세요",
                Toast.LENGTH_LONG).show();
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(activity,
                "NotebookLM 정식 앱을 설치하거나 업데이트한 뒤 다시 시도해 주세요",
                Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
