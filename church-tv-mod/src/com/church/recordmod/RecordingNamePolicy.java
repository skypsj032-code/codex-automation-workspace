package com.church.recordmod;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class RecordingNamePolicy {
    private static final String DEFAULT_NAME = "연세중앙교회";
    private static final TimeZone SEOUL = TimeZone.getTimeZone("Asia/Seoul");
    private static final int[] SUNDAY_STARTS = {7 * 60 + 35, 9 * 60 + 35, 12 * 60 + 25, 15 * 60 + 25, 19 * 60 + 5};
    static final Pattern AUTO_FILE = Pattern.compile(
        "^(연세중앙교회|새벽예배|주일(?:[1-5]부)?예배|삼일(?:1부)?예배|금요철야예배|매일밤기도회)"
        + "_(음성|영상)_([0-9]{4})([0-9]{2})([0-9]{2})_([0-9]{2})([0-9]{2})[0-9]{2}(_편집_[0-9]+)?(?: \\([0-9]+\\))?\\.[a-z0-9]+$");

    private RecordingNamePolicy() {}

    static String displayTitle(String filename) {
        Matcher name=AUTO_FILE.matcher(filename);
        if(!name.matches())return filename;
        return name.group(1)+" · "+(name.group(8)!=null?"편집본":name.group(2));
    }

    /** Epoch millis for the Seoul wall clock embedded in auto-generated recording filenames. */
    static String shareFilename(String storageName, String mime) {
        String ext = extensionForShare(storageName, mime);
        String title = displayTitle(storageName == null ? "" : storageName);
        String base = sanitizeShareTitle(title);
        if (base.isEmpty()) base = "녹화";
        String lower = base.toLowerCase(Locale.ROOT);
        if (lower.endsWith(ext.toLowerCase(Locale.ROOT))) return base;
        return base + ext;
    }

    private static String extensionForShare(String storageName, String mime) {
        if (storageName != null) {
            int dot = storageName.lastIndexOf('.');
            if (dot >= 0 && dot < storageName.length() - 1)
                return storageName.substring(dot).toLowerCase(Locale.ROOT);
        }
        if (mime == null) return ".mp4";
        switch (mime) {
            case "audio/mp4":
            case "audio/x-m4a":
                return ".m4a";
            case "audio/mpeg":
                return ".mp3";
            case "audio/aac":
                return ".aac";
            case "audio/wav":
            case "audio/x-wav":
                return ".wav";
            case "video/mp2t":
                return ".ts";
            case "audio/ogg":
                return ".ogg";
            case "video/webm":
                return ".webm";
            default:
                return mime.startsWith("audio/") ? ".m4a" : ".mp4";
        }
    }

    private static String sanitizeShareTitle(String raw) {
        if (raw == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?' || ch == '"' || ch == '<'
                || ch == '>' || ch == '|' || Character.isISOControl(ch)) out.append(' ');
            else out.append(ch);
        }
        String val = out.toString().trim().replaceAll("\\s{2,}", " ");
        while (val.endsWith(".")) val = val.substring(0, val.length() - 1).trim();
        return val.length() > 110 ? val.substring(0, 110).trim() : val;
    }

    static Long recordedInstantFromAutoName(String filename) {
        if (filename == null) return null;
        Matcher match = AUTO_FILE.matcher(filename);
        if (!match.matches()) return null;
        try {
            int year = Integer.parseInt(match.group(3));
            int month = Integer.parseInt(match.group(4));
            int day = Integer.parseInt(match.group(5));
            int hour = Integer.parseInt(match.group(6));
            int minute = Integer.parseInt(match.group(7));
            Calendar when = Calendar.getInstance(SEOUL, Locale.KOREA);
            when.clear();
            when.set(year, month - 1, day, hour, minute, 0);
            when.set(Calendar.MILLISECOND, 0);
            return when.getTimeInMillis();
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    public static String generate(boolean audio, String extension, long startedAt, long endedAt) {
        return generate(audio, extension, startedAt, endedAt, null);
    }

    public static String generate(boolean audio, String extension, long startedAt, long endedAt, String playbackTitle) {
        long timestamp = startedAt > 0 ? startedAt : endedAt;
        Calendar start = Calendar.getInstance(SEOUL, Locale.KOREA);
        start.setTimeInMillis(timestamp);
        int minute = start.get(Calendar.HOUR_OF_DAY) * 60 + start.get(Calendar.MINUTE);
        String fromTitle = worshipPrefixFromPlaybackTitle(playbackTitle);
        String prefix = fromTitle != null ? fromTitle : worshipName(start.get(Calendar.DAY_OF_WEEK), minute);
        SimpleDateFormat format = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.KOREA);
        format.setTimeZone(SEOUL);
        return prefix + "_" + (audio ? "음성" : "영상") + "_" + format.format(new Date(timestamp)) + extension;
    }

    static String worshipPrefixFromPlaybackTitle(String playbackTitle) {
        if (playbackTitle == null || playbackTitle.trim().isEmpty()) return null;
        String compact = playbackTitle.replace(" ", "").toLowerCase(Locale.ROOT);
        if (compact.contains("금요철야")) return "금요철야예배";
        if (compact.contains("삼일1부")) return "삼일1부예배";
        if (compact.contains("삼일예배") || compact.contains("삼일")) return "삼일예배";
        if (compact.contains("새벽예배") || compact.contains("새벽")) return "새벽예배";
        if (compact.contains("주일5부")) return "주일5부예배";
        if (compact.contains("주일4부")) return "주일4부예배";
        if (compact.contains("주일3부")) return "주일3부예배";
        if (compact.contains("주일2부")) return "주일2부예배";
        if (compact.contains("주일1부")) return "주일1부예배";
        if (compact.contains("매일밤기도") || compact.contains("기도회")) return "매일밤기도회";
        return null;
    }

    private static String worshipName(int day, int minute) {
        // ponytail: Approximate capture windows around the main church timetable.
        // Special services and events without a fixed time use the ordinary filename.
        if (minute >= 4 * 60 + 55 && minute < 6 * 60 + 40) return "새벽예배";
        if (day == Calendar.SUNDAY && minute < 21 * 60 + 30) {
            for (int i = SUNDAY_STARTS.length - 1; i >= 0; i--) {
                if (minute >= SUNDAY_STARTS[i]) return "주일" + (i + 1) + "부예배";
            }
        }
        if (day == Calendar.WEDNESDAY) {
            if (minute >= 19 * 60) return "삼일예배";
            if (minute >= 14 * 60 + 15 && minute < 16 * 60 + 30) return "삼일1부예배";
        }
        if (day == Calendar.FRIDAY && minute >= 20 * 60 + 30) return "금요철야예배";
        if (day == Calendar.MONDAY || day == Calendar.TUESDAY || day == Calendar.THURSDAY || day == Calendar.SATURDAY) {
            int end = day == Calendar.SATURDAY ? 21 * 60 : 21 * 60 + 30;
            if (minute >= 19 * 60 + 15 && minute < end) return "매일밤기도회";
        }
        return DEFAULT_NAME;
    }
}
