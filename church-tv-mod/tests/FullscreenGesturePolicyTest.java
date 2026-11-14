package com.church.recordmod;

public final class FullscreenGesturePolicyTest {
    static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        check(FullscreenGesturePolicy.drag(2, 3, 100, 1000, 12, false, true, true)==0,
            "small movements should not become a gesture");
        check(FullscreenGesturePolicy.drag(1, -100, 200, 1000, 12, false, true, true)==1,
            "left vertical swipe controls brightness");
        check(FullscreenGesturePolicy.drag(1, -100, 800, 1000, 12, false, true, true)==2,
            "right vertical swipe controls media volume");
        check(FullscreenGesturePolicy.drag(100, 8, 500, 1000, 12, false, true, true)==3,
            "horizontal swipe seeks a seekable recording");
        check(FullscreenGesturePolicy.drag(100, 8, 500, 1000, 12, true, true, true)==0,
            "live broadcasts must never be seeked");
        check(FullscreenGesturePolicy.drag(100, 8, 500, 1000, 12, false, false, true)==0,
            "a stream without seeking cannot be seeked");
        check(FullscreenGesturePolicy.drag(1, -100, 200, 1000, 12, false, true, false)==0,
            "disabled gestures do nothing");
        check(FullscreenGesturePolicy.seekTarget(10000, 120000, -300, 1000)==0,
            "seek is bounded at the start");
        check(FullscreenGesturePolicy.seekTarget(110000, 120000, 300, 1000)==120000,
            "seek is bounded at the end");
        check(FullscreenGesturePolicy.seekTarget(10000, 0, 300, 1000)==10000,
            "unknown duration is not seeked");
        int[] fit=FullscreenGesturePolicy.videoRect(1000, 500, 1600, 900, false);
        check(fit[0]==55 && fit[1]==0 && fit[2]==889 && fit[3]==500,
            "fit maintains aspect ratio");
        int[] crop=FullscreenGesturePolicy.videoRect(1000, 500, 1600, 900, true);
        check(crop[0]==0 && crop[1]==-31 && crop[2]==1000 && crop[3]==563,
            "crop fills without stretching");
        System.out.println("FULLSCREEN_GESTURE_POLICY_PASS");
    }
}
