package com.church.recordmod;

import android.graphics.Rect;
import android.view.View;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Emulator diagnostics for home vs video-search recent-query panels. */
final class SearchRecentDebug {
    private static final String TAG = "LogosboxRecent";

    private SearchRecentDebug() {}

    static void logPanel(String which, LinearLayout panel, EditText field, boolean imeVisible,
                         boolean showRecent, int historyCount) {
        if (panel == null) {
            android.util.Log.i(TAG, which + " panel=null");
            return;
        }
        int vis = panel.getVisibility();
        int child = panel.getChildCount();
        boolean focused = field != null && (field.isFocused() || field.hasFocus());
        boolean attached = panel.getParent() != null;
        int height = panel.getHeight();
        int measuredH = panel.getMeasuredHeight();
        float alpha = panel.getAlpha();
        float transY = panel.getTranslationY();
        Rect global = new Rect();
        boolean onScreen = panel.isShown() && panel.getGlobalVisibleRect(global);
        int fieldW = field == null ? -1 : field.getWidth();
        int fieldH = field == null ? -1 : field.getHeight();
        Rect fieldGlobal = new Rect();
        if (field != null) field.getGlobalVisibleRect(fieldGlobal);
        android.util.Log.i(TAG, which + " show=" + showRecent + " ime=" + imeVisible
            + " focus=" + focused + " hist=" + historyCount + " children=" + child
            + " vis=" + visibilityLabel(vis) + " attached=" + attached
            + " h=" + height + " mh=" + measuredH + " alpha=" + alpha + " ty=" + transY
            + " glob=" + global.width() + "x" + global.height() + "@" + global.top
            + " onScreen=" + onScreen
            + " field=" + fieldGlobal.width() + "x" + fieldGlobal.height() + "@" + fieldGlobal.top
            + " fw=" + fieldW);
        logAncestors(which, panel);
        panel.post(() -> {
            Rect after = new Rect();
            boolean visible = panel.isShown() && panel.getGlobalVisibleRect(after);
            float alphaNow=panel.getAlpha();
            android.util.Log.i(TAG, which + " post glob=" + after.width() + "x" + after.height()
                + "@" + after.top + " h=" + panel.getHeight() + " alpha=" + alphaNow
                + " onScreen=" + visible + (alphaNow>=1f?" fadeSettled":""));
        });
    }

    private static void logAncestors(String which, View view) {
        StringBuilder chain = new StringBuilder(which).append(" chain=");
        View current = view;
        int depth = 0;
        while (current != null && depth < 8) {
            if (depth > 0) chain.append(" <- ");
            chain.append(current.getClass().getSimpleName())
                .append("{v=").append(visibilityLabel(current.getVisibility()))
                .append(",a=").append(current.getAlpha())
                .append(",h=").append(current.getHeight())
                .append("}");
            ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
            depth++;
        }
        android.util.Log.i(TAG, chain.toString());
    }

    private static String visibilityLabel(int vis) {
        if (vis == View.VISIBLE) return "VISIBLE";
        if (vis == View.GONE) return "GONE";
        if (vis == View.INVISIBLE) return "INVISIBLE";
        return String.valueOf(vis);
    }
}
