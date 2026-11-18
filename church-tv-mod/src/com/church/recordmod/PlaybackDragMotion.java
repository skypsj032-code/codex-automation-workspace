package com.church.recordmod;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.PathInterpolator;

/** Moves the player's container while keeping its rendering surface mounted. */
final class PlaybackDragMotion {
    private static final PathInterpolator EASE = new PathInterpolator(.16f, 1f, .3f, 1f);
    private final View panel;
    private final float resistance;
    private final boolean keepOffset;
    private float initialOffset;
    private boolean enabled, committing;

    PlaybackDragMotion(View panel) { this(panel, false); }

    PlaybackDragMotion(View panel, boolean keepOffset) {
        this.panel = panel;
        this.keepOffset = keepOffset;
        resistance = AppleStyle.dp(panel.getContext(), 56);
    }

    boolean isCommitting() { return committing; }

    void begin() {
        if (committing) return;
        panel.animate().cancel();
        enabled = animationsEnabled(panel);
        if (!enabled) apply(0);
        initialOffset = panel.getTranslationY();
    }

    static boolean animationsEnabled(View view) {
        // Android 7 synchronizes SurfaceView movement with the surrounding views.
        return Build.VERSION.SDK_INT >= 24 && (Build.VERSION.SDK_INT >= 26
            ? ValueAnimator.areAnimatorsEnabled()
            : Settings.Global.getFloat(view.getContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f);
    }

    void follow(float displacement) {
        if (enabled) apply(FullscreenGesturePolicy.dragOffset(initialOffset + displacement, resistance));
    }

    void settle() {
        if (panel.getTranslationY() != 0) animateTo(0, 220).start();
    }

    void arrive(int direction) {
        if (!enabled) return;
        apply(-direction * AppleStyle.dp(panel.getContext(), 14));
        settle();
    }

    void commit(int direction, Runnable action) {
        if (!enabled) {
            action.run();
            return;
        }
        committing = true;
        float travel = Math.min(resistance * 2, Math.max(resistance * 1.3f,
            Math.abs(panel.getTranslationY()) + AppleStyle.dp(panel.getContext(), 12)));
        animateTo(direction * travel, 120).setListener(new AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override public void onAnimationCancel(Animator animation) { cancelled = true; }
            @Override public void onAnimationEnd(Animator animation) {
                panel.animate().setListener(null);
                committing = false;
                boolean proceed = !cancelled && panel.isShown() && panel.hasWindowFocus();
                if (!keepOffset || !proceed) apply(0);
                if (proceed) action.run();
            }
        }).start();
    }

    void cancel() {
        panel.animate().cancel();
        apply(0);
    }

    private float scale(float offset) {
        return 1f - .08f * Math.max(0, offset) / (resistance * 2);
    }

    private void apply(float offset) {
        float scale = scale(offset);
        panel.setTranslationY(offset);
        panel.setScaleX(scale);
        panel.setScaleY(scale);
    }

    private ViewPropertyAnimator animateTo(float offset, long millis) {
        float scale = scale(offset);
        return panel.animate().translationY(offset).scaleX(scale).scaleY(scale)
            .setInterpolator(EASE).setDuration(millis);
    }
}
