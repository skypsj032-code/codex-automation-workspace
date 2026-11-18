package com.church.recordmod;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** A muted preview with its own player, independent of the app's listening session. */
final class HomeLivePreview extends FrameLayout implements TextureView.SurfaceTextureListener {
    private final TextureView video;
    private final TextView status;
    private MediaPlayer player;
    private String stream;

    HomeLivePreview(Context context) {
        super(context);
        setBackground(AppleStyle.rounded(context, Color.BLACK, 12));
        setClipToOutline(true);
        video = new TextureView(context);
        video.setSurfaceTextureListener(this);
        addView(video, new LayoutParams(-1, -1));
        status = AppleStyle.label(context, "방송 연결 중…", 14, Color.WHITE, true);
        status.setGravity(Gravity.CENTER);
        status.setBackgroundColor(Color.BLACK);
        addView(status, new LayoutParams(-1, -1));
        TextView muted = AppleStyle.label(context, "무음", 12, Color.WHITE, true);
        int space = AppleStyle.dp(context, 8);
        muted.setPadding(space, space / 2, space, space / 2);
        muted.setBackground(AppleStyle.rounded(context, 0xd9000000, 9));
        LayoutParams badge = new LayoutParams(-2, -2, Gravity.END | Gravity.BOTTOM);
        badge.setMargins(space, space, space, space);
        addView(muted, badge);
        setContentDescription("라이브 미리보기 · 눌러서 소리와 함께 보기");
        setFocusable(true);
    }

    void setStream(String url) {
        if (android.text.TextUtils.equals(stream, url)) return;
        stream = url;
        release();
        retry();
    }

    void retry() {
        if (stream == null || player != null || !video.isAvailable()) return;
        try {
            player = new MediaPlayer();
            Surface surface = new Surface(video.getSurfaceTexture());
            try {
                player.setSurface(surface);
            } finally {
                surface.release();
            }
            status.setText("방송 연결 중…");
            player.setDataSource(stream);
            player.setVolume(0f, 0f);
            player.setOnPreparedListener(ready -> {
                if (ready == player) ready.start();
            });
            player.setOnVideoSizeChangedListener((source, width, height) -> {
                if (source != player || width <= 0 || height <= 0) return;
                float viewWidth = video.getWidth(), viewHeight = video.getHeight();
                if (viewWidth <= 0 || viewHeight <= 0) return;
                float scale = Math.min(viewWidth / width, viewHeight / height);
                Matrix fit = new Matrix();
                fit.setScale(width * scale / viewWidth, height * scale / viewHeight,
                    viewWidth / 2, viewHeight / 2);
                video.setTransform(fit);
            });
            player.setOnInfoListener((source, what, extra) -> {
                if (source == player && what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START)
                    status.setVisibility(View.GONE);
                return false;
            });
            player.setOnErrorListener((source, what, extra) -> {
                if (source == player) showUnavailable();
                return true;
            });
            player.setOnCompletionListener(source -> {
                if (source == player) showUnavailable();
            });
            player.prepareAsync();
        } catch (java.io.IOException | RuntimeException unavailable) {
            showUnavailable();
        }
    }

    private void release() {
        MediaPlayer previous = player;
        player = null;
        if (previous != null) previous.release();
        status.setVisibility(View.VISIBLE);
        status.setText("방송 연결 중…");
    }

    private void showUnavailable() {
        release();
        status.setText("눌러서 라이브 보기");
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY));
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) { retry(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {}
    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        release();
        return true;
    }
}
