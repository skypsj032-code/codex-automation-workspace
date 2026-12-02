package com.church.recordmod;

/** JVM-testable sermon resume rules shared with {@link SermonPlaybackResume}. */
final class SermonResumePolicy {
  private static final int NEAR_EDGE_MS = 15_000;

  private SermonResumePolicy() {}

  static String key(String offlineId, String alternate, String url, String date) {
        if (!isEmpty(offlineId)) return "id:" + offlineId.trim();
        if (!isEmpty(alternate)) return "alt:" + alternate.trim();
        String tail = isEmpty(url) ? "" : url.trim();
        String day = isEmpty(date) ? "" : date.trim();
        if (tail.isEmpty() && day.isEmpty()) return "";
        return "url:" + tail + "|" + day;
    }

    static boolean meaningful(int positionMs, int durationMs) {
        if (positionMs < NEAR_EDGE_MS) return false;
        if (durationMs > 0 && positionMs > durationMs - NEAR_EDGE_MS) return false;
        return true;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }
}