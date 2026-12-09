package com.church.recordmod;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Loads sermon and search posters. One place so a bad size cannot hide every thumbnail. */
final class PosterImages {
    private final MobileHomeActivity home;
    private final ExecutorService workers = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> cache = new LruCache<>(24);

    PosterImages(MobileHomeActivity home) { this.home = home; }

    void shutdown() {
        workers.shutdownNow();
        cache.evictAll();
    }

    void load(ImageView image, String url, int targetPx) {
        String address = absolute(url);
        if (address == null) return;
        int target = targetPx > 1 ? targetPx : image.getResources().getDisplayMetrics().widthPixels;
        String cacheKey = target + "\n" + address;
        Bitmap cached = cache.get(cacheKey);
        if (cached != null) {
            image.setImageBitmap(cached);
            return;
        }
        workers.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(address).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(7000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "YonseiChurchMobile/1.0 Android");
                if (conn.getResponseCode() != 200) return;
                InputStream in = conn.getInputStream();
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (out.size() + n > 4 * 1024 * 1024) break;
                    out.write(buffer, 0, n);
                }
                in.close();
                byte[] bytes = out.toByteArray();
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                options.inSampleSize = 1;
                int edge = Math.max(options.outWidth, options.outHeight);
                while (options.inSampleSize < 32 && edge / options.inSampleSize / 2 >= target)
                    options.inSampleSize *= 2;
                options.inJustDecodeBounds = false;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
                if (bmp == null) return;
                cache.put(cacheKey, bmp);
                home.uiHandler().post(() -> {
                    if (!home.isFinishing() && image.getParent() != null) image.setImageBitmap(bmp);
                });
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    /** Search results sometimes arrive as a path instead of a full address. */
    static String absolute(String url) {
        if (url == null) return null;
        String value = url.trim();
        if (value.startsWith("//")) value = "https:" + value;
        if (value.startsWith("http://") || value.startsWith("https://")) return value;
        if (value.startsWith("/")) return "https://app.yonsei.or.kr" + value;
        return null;
    }
}
