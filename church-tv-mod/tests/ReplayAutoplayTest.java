package com.church.recordmod;

public final class ReplayAutoplayTest {
    private static final String CURRENT = "https://example.com/current.mp4";
    private static final String FIRST = "https://example.com/first.mp4";
    private static final String LAST = "https://example.com/last.mp4";
    private static final String[] GROUP = {FIRST, CURRENT, "", "content://saved/video", CURRENT, LAST};

    public static void main(String[] args) {
        selection();
        countdown();
        System.out.println("ReplayAutoplayTest PASS");
    }

    private static void selection() {
        check(0, choose(CURRENT, FIRST, 1), "preferred group member wins");
        check(ReplayAutoplay.PREFERRED, choose(CURRENT, "https://example.org/next", 1),
            "valid explicit URL may be absent from the group");
        check(5, choose(CURRENT, "https://no host/video", 1), "malformed URL falls back");
        check(5, choose(CURRENT, CURRENT, 1), "skip saved, missing and duplicate URLs");
        check(ReplayAutoplay.NONE, choose(LAST, "", 5), "group ends without wrapping");
        check(ReplayAutoplay.NONE, choose("content://saved/video", FIRST, 1), "saved source is excluded");
        check(ReplayAutoplay.NONE, choose(CURRENT, "", -1), "no fallback without a group position");
    }

    private static int choose(String current, String preferred, int index) {
        return ReplayAutoplay.nextIndex(current, preferred, index, GROUP.length, i -> GROUP[i]);
    }

    private static void countdown() {
        ReplayAutoplay autoplay = new ReplayAutoplay();
        autoplay.schedule(1_500);
        check(10, autoplay.remainingSeconds(1_500, true), "show ten seconds immediately");
        check(1, autoplay.remainingSeconds(11_499, true), "no advance before ten seconds");
        check(0, autoplay.remainingSeconds(11_500, true), "advance at ten seconds");
        check(ReplayAutoplay.NONE, autoplay.remainingSeconds(11_501, true), "advance only once");

        autoplay.schedule(12_000);
        autoplay.cancel();
        check(ReplayAutoplay.NONE, autoplay.remainingSeconds(22_001, true), "cancel removes the deadline");

        autoplay.schedule(23_000);
        check(ReplayAutoplay.NONE, autoplay.remainingSeconds(24_000, false), "losing eligibility cancels");
        check(ReplayAutoplay.NONE, autoplay.remainingSeconds(33_000, true), "focus return cannot rearm");

        autoplay.schedule(34_000);
        check(ReplayAutoplay.NONE, autoplay.remainingSeconds(44_000, false), "recheck eligibility at expiry");
    }

    private static void check(int expected, int actual, String message) {
        if (expected != actual) throw new AssertionError(message + ": expected " + expected + ", got " + actual);
    }
}
