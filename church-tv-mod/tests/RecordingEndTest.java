package com.church.recordmod;

public final class RecordingEndTest {
    public static void main(String[] args) {
        RecordingEnd capture = new RecordingEnd(41);
        check(!capture.request(40, true), "stale confirmation cannot discard a new recording");
        check(capture.request(41, true), "accept explicit discard");
        check(!capture.request(41, false), "a later save cannot override discard");
        check(capture.finish() && capture.isDiscarding(), "worker skips publishing discarded capture");

        RecordingEnd saving = new RecordingEnd(42);
        check(saving.request(42, false), "accept save");
        check(!saving.request(42, true), "discard cannot interrupt saving");
        check(!saving.finish() && !saving.isDiscarding(), "worker publishes on save");

        RecordingEnd finished = new RecordingEnd(43);
        check(!finished.finish(), "natural completion keeps the recording");
        check(!finished.request(43, true), "discard cannot race publication");
        System.out.println("RECORDING_END_PASS");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
