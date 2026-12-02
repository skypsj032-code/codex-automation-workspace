package com.church.recordmod;

import android.graphics.Bitmap;

/** In-memory last frame for the mini player across tab switches. */
final class MiniPlaybackThumbnail {
    private static Bitmap frame;
    private static String url = "";

    private MiniPlaybackThumbnail() {}

    static synchronized Bitmap get(String sessionUrl) {
        if (frame == null || sessionUrl == null || !sessionUrl.equals(url)) return null;
        return frame;
    }

    static synchronized void remember(String sessionUrl, Bitmap bitmap) {
        if (bitmap == null || sessionUrl == null || sessionUrl.isEmpty()) return;
        if (url != null && !url.equals(sessionUrl)) clear();
        url = sessionUrl;
        frame = bitmap;
    }

    static synchronized void clear() {
        url = "";
        frame = null;
    }
}