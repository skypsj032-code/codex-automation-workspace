package com.church.recordmod;

import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Emulator diagnostics for home vs video-search recent-query panels. */
final class SearchRecentDebug {
    private static final String TAG = "LogosboxRecent";

    private SearchRecentDebug() {}

    static void logPanel(String which, LinearLayout panel, EditText field, boolean imeVisible,
                         boolean showRecent, int historyCount) {
        int vis = panel == null ? -1 : panel.getVisibility();
        int child = panel == null ? -1 : panel.getChildCount();
        int fieldId = field == null ? 0 : field.getId();
        boolean focused = field != null && (field.isFocused() || field.hasFocus());
        boolean attached = panel != null && panel.getParent() != null;
        int height = panel == null ? -1 : panel.getHeight();
        android.util.Log.i(TAG, which + " show=" + showRecent + " ime=" + imeVisible
            + " focus=" + focused + " hist=" + historyCount + " children=" + child
            + " vis=" + visibilityLabel(vis) + " attached=" + attached + " h=" + height
            + " field=" + fieldId + " w=" + fieldWidth(field));
    }

    private static String visibilityLabel(int vis) {
        if (vis == View.VISIBLE) return "VISIBLE";
        if (vis == View.GONE) return "GONE";
        if (vis == View.INVISIBLE) return "INVISIBLE";
        return String.valueOf(vis);
    }

    private static int fieldWidth(EditText field) {
        return field == null ? -1 : field.getWidth();
    }
}