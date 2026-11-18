package com.church.recordmod;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.ViewConfiguration;

/** Lets normal card taps and scrolling run until a stationary press starts editing. */
final class HomeCardDrag {
    interface Host {
        HomeLayout.Card cardAt(float rawX, float rawY);
        boolean emptyHomeAt(float rawX, float rawY);
        int pressDelayMillis();
        void showHold(HomeLayout.Card card, int remainingMillis);
        void clearHold(HomeLayout.Card card);
        void begin(HomeLayout.Card card, MotionEvent cancel);
        void update(HomeLayout.Card card, float rawX, float rawY);
        void end(HomeLayout.Card card, float rawX, float rawY, boolean commit);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Host host;
    private final float slopSquared;
    private static final int HOLD_HINT_DELAY_MS = 350;
    private final Runnable longPress = this::beginDrag;
    private final Runnable holdHint = this::showHoldHint;
    private HomeLayout.Card candidate, dragging;
    private MotionEvent down;
    private float startX, startY, rawX, rawY;
    private boolean consuming;

    HomeCardDrag(Context context, Host host) {
        this.host = host;
        int slop = ViewConfiguration.get(context).getScaledTouchSlop();
        slopSquared = slop * slop;
    }

    boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            cancel();
            startX = rawX = event.getRawX();
            startY = rawY = event.getRawY();
            candidate = host.cardAt(rawX, rawY);
            if (candidate != null || host.emptyHomeAt(rawX, rawY)) {
                down = MotionEvent.obtain(event);
                int delay = host.pressDelayMillis();
                if (candidate != null && delay > HOLD_HINT_DELAY_MS)
                    handler.postDelayed(holdHint, HOLD_HINT_DELAY_MS);
                handler.postDelayed(longPress, delay);
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean consumed = consuming;
            if (action == MotionEvent.ACTION_UP) {
                rawX = event.getRawX();
                rawY = event.getRawY();
            }
            clearPress();
            consuming = false;
            finishDrag(action == MotionEvent.ACTION_UP);
            return consumed;
        }
        if (event.getPointerCount() > 1) {
            clearPress();
            finishDrag(false);
            // A drag already canceled the child's stream. Swallow its remaining events.
            return consuming;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            rawX = event.getRawX();
            rawY = event.getRawY();
            if (dragging != null) {
                host.update(dragging, rawX, rawY);
            } else if (down != null) {
                float dx = rawX - startX, dy = rawY - startY;
                if (dx * dx + dy * dy > slopSquared) clearPress();
            }
        }
        return consuming;
    }

    void cancel() {
        clearPress();
        consuming = false;
        finishDrag(false);
    }

    private void beginDrag() {
        boolean stillOnTarget = candidate == null ? host.emptyHomeAt(rawX, rawY)
            : candidate == host.cardAt(rawX, rawY);
        if (down == null || !stillOnTarget) {
            clearPress();
            return;
        }
        dragging = candidate;
        MotionEvent cancel = MotionEvent.obtain(down);
        clearPress();
        consuming = true;
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        try {
            host.begin(dragging, cancel);
        } finally {
            cancel.recycle();
        }
    }

    private void showHoldHint() {
        if (down != null && candidate != null && candidate == host.cardAt(rawX, rawY))
            host.showHold(candidate, host.pressDelayMillis() - HOLD_HINT_DELAY_MS);
    }

    private void clearPress() {
        handler.removeCallbacks(longPress);
        handler.removeCallbacks(holdHint);
        if (candidate != null) host.clearHold(candidate);
        candidate = null;
        if (down != null) {
            down.recycle();
            down = null;
        }
    }

    private void finishDrag(boolean commit) {
        HomeLayout.Card card = dragging;
        dragging = null;
        if (card != null) host.end(card, rawX, rawY, commit);
    }
}
