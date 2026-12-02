package com.church.recordmod;

/** Host-testable classification for background FGS launch denials (Android 12+). */
final class ForegroundServiceStartPolicy {
    private ForegroundServiceStartPolicy() {}

    static boolean isLaunchDenial(Throwable error) {
        return error instanceof IllegalStateException || error instanceof SecurityException;
    }
}