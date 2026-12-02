package com.church.recordmod;

/** Shared visibility rule for home and video-search recent-query panels. */
final class SearchRecentHistory {
    private SearchRecentHistory() {}

    static boolean shouldShow(boolean imeVisible) {
        return imeVisible;
    }
}