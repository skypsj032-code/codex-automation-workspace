package com.church.recordmod;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;

/**
 * Shares an audio content URI with the officially installed NotebookLM app.
 * Does not implement or impersonate Google's private upload API.
 * NotebookLM owns notebook selection, authentication and upload progress.
 */
public final class NotebookShare {
    private static final String NOTEBOOK_PACKAGE =
        "com.google.android.apps.labs.language.tailwind";

    private NotebookShare() {}

    static boolean tryShareAudio(Activity activity,Uri uri,String mime,String displayName){
        if(uri==null)return false;
        String type=mime!=null&&mime.startsWith("audio/")?mime:"audio/*";
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setPackage(NOTEBOOK_PACKAGE);
            send.setType(type);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.setClipData(ClipData.newUri(activity.getContentResolver(),
                displayName == null ? "음성 파일" : displayName, uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(send);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }
    static Intent mediaIntent(Activity activity,Uri uri,String mime,String name){
        return mediaData(activity,uri,mime,name).setClass(activity,NotebookShareActivity.class);
    }
    static Intent mediaData(Activity activity,Uri uri,String mime,String name){
        Intent intent=new Intent();
        intent.setData(uri);intent.putExtra("notebook_media_mime",mime);intent.putExtra("notebook_media_name",name);
        intent.setClipData(ClipData.newUri(activity.getContentResolver(),name==null?"음성 또는 영상":name,uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return intent;
    }
}
