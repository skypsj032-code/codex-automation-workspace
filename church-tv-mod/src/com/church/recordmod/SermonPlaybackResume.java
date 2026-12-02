package com.church.recordmod;

import android.content.Context;
import android.content.SharedPreferences;
/** Local on-demand playback position for sermon streams (not live). */
public final class SermonPlaybackResume {
    private static final String PREFS = "logosbox_sermon_resume";
    private SermonPlaybackResume() {}

    public static String key(String offlineId, String alternate, String url, String date) {
        return SermonResumePolicy.key(offlineId, alternate, url, date);
    }

    public static int read(Context context, String resumeKey) {
        if (context == null || isEmpty(resumeKey)) return 0;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!resumeKey.equals(prefs.getString("key", ""))) return 0;
        int position = Math.max(0, prefs.getInt("position", 0));
        int duration = prefs.getInt("duration", 0);
        return meaningful(position, duration) ? position : 0;
    }

    public static boolean meaningful(int positionMs, int durationMs) {
        return SermonResumePolicy.meaningful(positionMs, durationMs);
    }

    public static void save(Context context, String resumeKey, int positionMs, int durationMs) {
        if (context == null || isEmpty(resumeKey)) return;
        SharedPreferences.Editor editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        if (!meaningful(positionMs, durationMs)) {
            if (resumeKey.equals(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("key", ""))) {
                editor.remove("key").remove("position").remove("duration").apply();
            }
            return;
        }
        editor.putString("key", resumeKey)
            .putInt("position", positionMs)
            .putInt("duration", durationMs)
            .apply();
    }

    public static void clear(Context context, String resumeKey) {
        if (context == null || isEmpty(resumeKey)) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (resumeKey.equals(prefs.getString("key", ""))) {
            prefs.edit().remove("key").remove("position").remove("duration").apply();
        }
    }

    private static boolean isEmpty(String value) {
        return value == null || value.trim().isEmpty();
    }
}