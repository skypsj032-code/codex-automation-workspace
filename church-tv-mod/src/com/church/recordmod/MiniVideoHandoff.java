package com.church.recordmod;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;

/** Bridges the video position between the Home and player windows with one frame. */
final class MiniVideoHandoff {
    private static final String BOUNDS = "mini_video_bounds";
    private static final String FRAME = "mini_video_frame";

    private final ViewGroup root;
    private final PersistentVideoSurface video;
    private final Handler main;
    private final Bitmap probe = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888);
    private final Runnable checkFrame = this::checkFrame;
    private final View.OnLayoutChangeListener matchVideo = (v,l,t,r,b,ol,ot,or,ob) -> layoutPreview();
    private View cover;
    private ImageView preview;
    private boolean closed;
    private long playingSince;

    private MiniVideoHandoff(ViewGroup root, PersistentVideoSurface video, Handler main) {
        this.root = root;
        this.video = video;
        this.main = main;
    }

    static void attach(Intent intent, Rect origin, Bitmap frame) {
        if (origin != null && frame != null) intent.putExtra(BOUNDS, origin).putExtra(FRAME, frame);
    }

    static Rect boundsOnScreen(View view) {
        int[] position = new int[2];
        view.getLocationOnScreen(position);
        return new Rect(position[0], position[1], position[0] + view.getWidth(), position[1] + view.getHeight());
    }

    static MiniVideoHandoff enter(Intent intent, ViewGroup root, View target, PersistentVideoSurface video, Handler main) {
        Rect origin = intent.getParcelableExtra(BOUNDS);
        Bitmap frame = intent.getParcelableExtra(FRAME);
        intent.removeExtra(BOUNDS);
        intent.removeExtra(FRAME);
        if (origin == null || origin.isEmpty() || frame == null || !PlaybackDragMotion.animationsEnabled(root)) return null;
        MiniVideoHandoff handoff = new MiniVideoHandoff(root, video, main);
        root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                Rect window = boundsOnScreen(root);
                Rect destination = boundsOnScreen(target);
                if (!handoff.closed && Rect.intersects(window, origin) && !destination.isEmpty())
                    handoff.animate(origin, destination, window, frame);
                return true;
            }
        });
        return handoff;
    }

    private void animate(Rect origin, Rect destination, Rect window, Bitmap frame) {
        cover = new View(root.getContext());
        cover.setBackgroundColor(AppleStyle.CANVAS);
        preview = new ImageView(root.getContext());
        preview.setBackgroundColor(Color.BLACK);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setImageBitmap(frame);
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        destination.offset(-window.left, -window.top);
        cover.layout(destination.left, destination.top, destination.right, destination.bottom);
        preview.layout(destination.left, destination.top, destination.right, destination.bottom);
        preview.setPivotX(0);
        preview.setPivotY(0);
        preview.setScaleX((float) origin.width() / destination.width());
        preview.setScaleY((float) origin.height() / destination.height());
        preview.setTranslationX(origin.left - window.left - destination.left);
        preview.setTranslationY(origin.top - window.top - destination.top);
        root.getOverlay().add(cover);
        root.getOverlay().add(preview);
        Log.i("LogosboxMotion", "MINI_VIDEO_EXPAND " + origin.width() + "x" + origin.height()
            + " -> " + destination.width() + "x" + destination.height());
        preview.animate().translationX(0).translationY(0).scaleX(1f).scaleY(1f).setDuration(310)
            .setInterpolator(new PathInterpolator(.24f, .65f, .3f, 1f))
            .withEndAction(() -> {
                root.getOverlay().remove(cover);
                cover = null;
                video.addOnLayoutChangeListener(matchVideo);
                layoutPreview();
                Log.i("LogosboxMotion", "MINI_VIDEO_EXPAND_DONE");
                checkFrame();
            }).start();
    }

    private void layoutPreview() {
        if (preview != null && video.getWidth() > 0 && video.getHeight() > 0)
            preview.layout(video.getLeft(), video.getTop(), video.getRight(), video.getBottom());
    }

    private void checkFrame() {
        if (closed) return;
        boolean playing = video.isPlaying();
        long now = SystemClock.uptimeMillis();
        if (!playing) playingSince = 0;
        else if (playingSince == 0) playingSince = now;
        else if (now - playingSince > 1500) { close(); return; }
        // ponytail: keep the last frame while paused until the new surface receives a buffer.
        if (video.hasSurface()) {
            try {
                PixelCopy.request(video, probe, result -> {
                    if (closed) return;
                    if (result == PixelCopy.SUCCESS && frameLooksReady(probe)) close();
                    else main.postDelayed(checkFrame, video.isPlaying() ? 65 : 300);
                }, main);
                return;
            } catch (IllegalArgumentException unavailable) { /* Surface was replaced between frames. */ }
        }
        main.postDelayed(checkFrame, playing ? 65 : 300);
    }

    private static boolean frameLooksReady(Bitmap probe) {
        if (probe == null || probe.isRecycled()) return false;
        int pixel = probe.getPixel(0, 0);
        if (Color.alpha(pixel) < 8) return false;
        int rgb = Color.red(pixel) + Color.green(pixel) + Color.blue(pixel);
        return rgb > 36;
    }

    void close() {
        if (closed) return;
        closed = true;
        main.removeCallbacks(checkFrame);
        video.removeOnLayoutChangeListener(matchVideo);
        if (cover != null) root.getOverlay().remove(cover);
        if (preview != null) {
            preview.animate().cancel();
            root.getOverlay().remove(preview);
        }
        cover = null;
        preview = null;
    }
}
