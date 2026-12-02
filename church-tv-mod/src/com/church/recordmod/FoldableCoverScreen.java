package com.church.recordmod;

/** Galaxy Z Flip class cover display (~square, not unfolded inner). */
final class FoldableCoverScreen {
    static final int COVER_MIN_DP = 280;
    static final int COVER_MAX_MIN_DP = 400;
    static final int COVER_MAX_LONG_DP = 430;
    static final float COVER_MAX_ASPECT = 1.35f;

    private FoldableCoverScreen() {}

    static boolean isCover(int screenWidthDp, int screenHeightDp, int smallestScreenWidthDp) {
        if (FoldableScreen.isWide(screenWidthDp, screenHeightDp, smallestScreenWidthDp)) return false;
        int min = Math.min(screenWidthDp, screenHeightDp);
        int max = Math.max(screenWidthDp, screenHeightDp);
        if (min < COVER_MIN_DP || min > COVER_MAX_MIN_DP) return false;
        if (max > COVER_MAX_LONG_DP) return false;
        return (float) max / (float) min <= COVER_MAX_ASPECT;
    }
}