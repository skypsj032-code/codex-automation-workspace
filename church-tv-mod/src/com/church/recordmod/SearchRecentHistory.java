package com.church.recordmod;

/** Shared visibility rule for home and video-search recent-query panels. */
final class SearchRecentHistory {
    enum Screen {HOME, SEARCH_RESULTS}

    private SearchRecentHistory() {}

    /** Show while the IME is open and the search field owns focus (home + results). */
    static boolean shouldShow(boolean imeVisible, boolean fieldFocused) {
        return imeVisible && fieldFocused;
    }

    /** Table-driven helper for JVM QA (home vs results entry state). */
    static boolean shouldShow(Screen screen, boolean imeVisible, boolean fieldFocused,
                              boolean resultsHaveQuery) {
        if (!shouldShow(imeVisible, fieldFocused)) return false;
        if (screen == Screen.SEARCH_RESULTS && resultsHaveQuery && !fieldFocused) return false;
        return true;
    }
}