package com.church.recordmod;

import android.app.Activity;
import android.view.View;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** Hides bottom navigation and mini player while the IME is visible. */
final class ImeChrome {
    private final View contentRoot;
    private final View bottomTabs;
    private final View navDivider;
    private final View miniPlayer;
    private final java.util.function.BooleanSupplier pipActive;
    private final Runnable onImeHidden;
    private final java.util.function.Consumer<Boolean> onImeVisible;
    private boolean hiddenByIme;
    private int baseContentBottomPadding;

    private ImeChrome(View contentRoot, View bottomTabs, View navDivider, View miniPlayer,
                      java.util.function.BooleanSupplier pipActive, Runnable onImeHidden,
                      java.util.function.Consumer<Boolean> onImeVisible) {
        this.contentRoot = contentRoot;
        this.bottomTabs = bottomTabs;
        this.navDivider = navDivider;
        this.miniPlayer = miniPlayer;
        this.pipActive = pipActive;
        this.onImeHidden = onImeHidden;
        this.onImeVisible = onImeVisible;
        if (contentRoot != null) baseContentBottomPadding = contentRoot.getPaddingBottom();
    }

    static void install(Activity activity, View contentRoot, View bottomTabs, View navDivider,
                        View miniPlayer, java.util.function.BooleanSupplier pipActive, Runnable onImeHidden,
                        java.util.function.Consumer<Boolean> onImeVisible) {
        ImeChrome chrome = new ImeChrome(contentRoot, bottomTabs, navDivider, miniPlayer,
            pipActive, onImeHidden, onImeVisible);
        View decor = activity.getWindow().getDecorView();
        ViewCompat.setOnApplyWindowInsetsListener(decor, (v, insets) -> {
            if (pipActive.getAsBoolean()) return insets;
            boolean ime = insets.isVisible(WindowInsetsCompat.Type.ime());
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.navigationBars()
                | WindowInsetsCompat.Type.ime());
            chrome.apply(ime);
            if (contentRoot != null) {
                contentRoot.setPadding(contentRoot.getPaddingLeft(), contentRoot.getPaddingTop(),
                    contentRoot.getPaddingRight(), chrome.baseContentBottomPadding + bars.bottom);
            }
            return insets;
        });
        ViewCompat.requestApplyWindowInsets(decor);
    }

    private void apply(boolean ime) {
        boolean wasHidden = hiddenByIme;
        hiddenByIme = ime;
        int vis = ime ? View.GONE : View.VISIBLE;
        if (bottomTabs != null) bottomTabs.setVisibility(vis);
        if (navDivider != null) navDivider.setVisibility(vis);
        if (miniPlayer != null) miniPlayer.setVisibility(ime ? View.GONE : View.VISIBLE);
        if (onImeVisible != null) onImeVisible.accept(ime);
        if (wasHidden && !ime && onImeHidden != null) onImeHidden.run();
    }

    boolean hiddenByIme() {
        return hiddenByIme;
    }
}