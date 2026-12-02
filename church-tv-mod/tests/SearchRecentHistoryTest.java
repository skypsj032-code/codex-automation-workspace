package com.church.recordmod;

public final class SearchRecentHistoryTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        check(SearchRecentHistory.shouldShow(true, true), "ime+focus shows");
        check(!SearchRecentHistory.shouldShow(true, false), "ime without focus hides");
        check(!SearchRecentHistory.shouldShow(false, true), "focus without ime hides");
        check(!SearchRecentHistory.shouldShow(false, false), "idle hides");

        check(SearchRecentHistory.shouldShow(SearchRecentHistory.Screen.HOME, true, true, false),
            "home keyboard up");
        check(SearchRecentHistory.shouldShow(SearchRecentHistory.Screen.SEARCH_RESULTS, true, true, true),
            "results focused keyboard up");
        check(!SearchRecentHistory.shouldShow(SearchRecentHistory.Screen.SEARCH_RESULTS, false, false, true),
            "results first entry idle");
        check(!SearchRecentHistory.shouldShow(SearchRecentHistory.Screen.SEARCH_RESULTS, true, false, true),
            "results keyboard up but field not focused");

        System.out.println("SEARCH_RECENT_HISTORY_PASS");
    }
}