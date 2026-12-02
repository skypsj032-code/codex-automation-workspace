package com.church.recordmod;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Galaxy Z Fold–class patterns: cap readable width on sw600dp+ inner displays
 * and center the phone shell; cover/narrow configs stay edge-to-edge.
 */
final class FoldableLayout {
    private FoldableLayout() {}

    static boolean isWideScreen(Configuration configuration) {
        if (configuration == null) return false;
        return FoldableScreen.isWide(configuration.screenWidthDp, configuration.screenHeightDp,
            configuration.smallestScreenWidthDp);
    }

    static int contentWidthPx(Context context, Configuration configuration) {
        if (!isWideScreen(configuration)) return ViewGroup.LayoutParams.MATCH_PARENT;
        int capped = AppleStyle.dp(context, FoldableScreen.MAX_CONTENT_WIDTH_DP);
        int full = (int) (configuration.screenWidthDp
            * context.getResources().getDisplayMetrics().density + 0.5f);
        return Math.min(capped, full);
    }

    /** Letterboxed root that centers {@code shell} on wide inner / unfolded layouts. */
    static FrameLayout attach(Activity activity, View shell) {
        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(AppleStyle.CANVAS);
        root.addView(shell, shellLayoutParams(activity));
        return root;
    }

    static FrameLayout.LayoutParams shellLayoutParams(Activity activity) {
        Configuration configuration = activity.getResources().getConfiguration();
        int width = contentWidthPx(activity, configuration);
        FrameLayout.LayoutParams params =
            new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.MATCH_PARENT);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        return params;
    }

    static void relayoutShell(Activity activity, View shell) {
        if (shell == null) return;
        ViewGroup parent = shell.getParent() instanceof ViewGroup
            ? (ViewGroup) shell.getParent() : null;
        if (parent == null) return;
        shell.setLayoutParams(shellLayoutParams(activity));
    }
}