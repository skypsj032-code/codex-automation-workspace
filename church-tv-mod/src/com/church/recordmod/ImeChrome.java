package com.church.recordmod;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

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
        View insetRoot = contentRoot != null ? contentRoot : activity.getWindow().getDecorView();
        insetRoot.setOnApplyWindowInsetsListener((v, insets) -> {
            if (pipActive.getAsBoolean()) return insets;
            boolean ime;
            int bottomInset;
            if (Build.VERSION.SDK_INT >= 30) {
                int imeInset = insets.getInsets(WindowInsets.Type.ime()).bottom;
                ime = insets.isVisible(WindowInsets.Type.ime())
                    || imeInset > AppleStyle.dp(v.getContext(), 72);
                bottomInset = insets.getInsets(WindowInsets.Type.ime()
                    | WindowInsets.Type.navigationBars()).bottom;
            } else {
                bottomInset = insets.getSystemWindowInsetBottom();
                ime = bottomInset > chrome.estimateImeThreshold(v);
            }
            chrome.apply(ime);
            if (contentRoot != null) {
                contentRoot.setPadding(contentRoot.getPaddingLeft(), contentRoot.getPaddingTop(),
                    contentRoot.getPaddingRight(), chrome.baseContentBottomPadding + bottomInset);
            }
            return insets;
        });
        insetRoot.requestApplyInsets();
    }

    private int estimateImeThreshold(View root) {
        Rect frame = new Rect();
        root.getWindowVisibleDisplayFrame(frame);
        int screen = root.getRootView().getHeight();
        int navBar = screen > frame.bottom ? screen - frame.bottom : 0;
        return navBar + AppleStyle.dp(root.getContext(), 96);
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