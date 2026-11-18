package com.church.recordmod;

/** The first terminal decision belongs to one capture and wins against later commands. */
final class RecordingEnd {
    final long token;
    private boolean finishing;
    private volatile boolean discard;

    RecordingEnd(long token) {
        this.token = token;
    }

    synchronized boolean request(long token, boolean discard) {
        if (finishing || this.token != token) return false;
        finishing = true;
        this.discard = discard;
        return true;
    }

    synchronized boolean finish() {
        finishing = true;
        return discard;
    }

    boolean isDiscarding() {
        return discard;
    }
}
