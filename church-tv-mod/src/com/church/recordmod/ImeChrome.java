package com.church.recordmod;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** Hides bottom navigation and mini player while the IME is visible. */
final class ImeChrome {
    private final View bottomTabs;
    private final View navDivider;
    private final View miniPlayer;
    private final java.util.function.BooleanSupplier pipActive;
    private final Runnable onImeHidden;
    private final java.util.function.Consumer<Boolean> onImeVisible;
    private boolean hiddenByIme;
    private ImeChrome(View bottomTabs, View navDivider, View miniPlayer,
                      java.util.function.BooleanSupplier pipActive, Runnable onImeHidden,
                      java.util.function.Consumer<Boolean> onImeVisible) {
        this.bottomTabs = bottomTabs;
        this.navDivider = navDivider;
        this.miniPlayer = miniPlayer;
        this.pipActive = pipActive;
        this.onImeHidden = onImeHidden;
        this.onImeVisible = onImeVisible;
    }

    static void install(Activity activity, View bottomTabs, View navDivider,
                        View miniPlayer, java.util.function.BooleanSupplier pipActive, Runnable onImeHidden,
                        java.util.function.Consumer<Boolean> onImeVisible) {
        ImeChrome chrome = new ImeChrome(bottomTabs, navDivider, miniPlayer,
            pipActive, onImeHidden, onImeVisible);
        View decor = activity.getWindow().getDecorView();
        decor.setOnApplyWindowInsetsListener((v, insets) -> {
            if (pipActive.getAsBoolean()) return insets;
            // ponytail: The decor already fits system bars and adjustResize fits the IME.
            boolean ime = Build.VERSION.SDK_INT >= 30 ? insets.isVisible(WindowInsets.Type.ime())
                : insets.getSystemWindowInsetBottom() > chrome.estimateImeThreshold(v);
            chrome.apply(ime);
            return insets;
        });
        decor.requestApplyInsets();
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
