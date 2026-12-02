package com.church.recordmod;

/** Pure foldable width heuristics (sw600dp+ inner / unfolded) for JVM tests. */
final class FoldableScreen {
    static final int WIDE_SMALLEST_WIDTH_DP = 600;
    static final int MAX_CONTENT_WIDTH_DP = 720;

    private FoldableScreen() {}

    static boolean isWide(int screenWidthDp, int screenHeightDp, int smallestScreenWidthDp) {
        if (smallestScreenWidthDp >= WIDE_SMALLEST_WIDTH_DP) return true;
        return screenWidthDp >= WIDE_SMALLEST_WIDTH_DP && screenHeightDp >= 400;
    }
}