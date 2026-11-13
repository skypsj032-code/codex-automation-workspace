package com.church.recordmod;

public final class RecordingShortcutPolicyTest {
    private static void check(RecordingShortcutPolicy.Decision expected,
                              boolean audio, boolean active, boolean activeAudio,
                              boolean saving, String url, boolean enabled, boolean wifi) {
        RecordingShortcutPolicy.Decision actual = RecordingShortcutPolicy.decide(
            audio, active, activeAudio, saving, url, enabled, wifi);
        if(actual != expected) throw new AssertionError("Expected " + expected + " but got " + actual);
    }
    public static void main(String[] args) {
        String stream="https://example.invalid/live.m3u8";
        check(RecordingShortcutPolicy.Decision.START_VIDEO, false,false,false,false,stream,true,true);
        check(RecordingShortcutPolicy.Decision.START_AUDIO, true,false,false,false,stream,true,true);
        check(RecordingShortcutPolicy.Decision.STOP, false,true,false,false,stream,false,false);
        check(RecordingShortcutPolicy.Decision.STOP, true,true,true,false,stream,false,false);
        check(RecordingShortcutPolicy.Decision.BUSY, true,true,false,false,stream,true,true);
        check(RecordingShortcutPolicy.Decision.BUSY, false,true,true,false,stream,true,true);
        check(RecordingShortcutPolicy.Decision.SAVING, true,true,true,true,stream,true,true);
        check(RecordingShortcutPolicy.Decision.SAVING, false,false,false,true,stream,true,true);
        check(RecordingShortcutPolicy.Decision.NO_SOURCE, true,false,false,false,"content://media/1",true,true);
        check(RecordingShortcutPolicy.Decision.NO_SOURCE, true,false,false,false,null,true,true);
        check(RecordingShortcutPolicy.Decision.DISABLED, true,false,false,false,stream,false,true);
        check(RecordingShortcutPolicy.Decision.WIFI_REQUIRED, false,false,false,false,stream,true,false);
        System.out.println("RECORDING_SHORTCUT_POLICY_PASS");
    }
}
