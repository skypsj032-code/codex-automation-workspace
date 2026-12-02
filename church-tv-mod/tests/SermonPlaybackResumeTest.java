package com.church.recordmod;

public final class SermonPlaybackResumeTest {
    public static void main(String[] args) {
        check(!SermonResumePolicy.meaningful(0, 120_000), "start is ignored");
        check(!SermonResumePolicy.meaningful(14_999, 120_000), "near start is ignored");
        check(!SermonResumePolicy.meaningful(110_000, 120_000), "near end is ignored");
        check(SermonResumePolicy.meaningful(60_000, 120_000), "middle is resumed");
        check("id:abc".equals(SermonResumePolicy.key("abc", "", "", "")), "offline id key");
        System.out.println("SermonPlaybackResumeTest PASS");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}