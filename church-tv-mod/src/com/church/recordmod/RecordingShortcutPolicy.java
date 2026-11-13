package com.church.recordmod;

final class RecordingShortcutPolicy {
    enum Decision { START_VIDEO, START_AUDIO, STOP, BUSY, SAVING, NO_SOURCE, DISABLED, WIFI_REQUIRED }
    static boolean supports(String url) {
        return url!=null && (url.startsWith("http://") || url.startsWith("https://"));
    }
    static Decision decide(boolean audio, boolean active, boolean activeAudio, boolean saving,
                           String url, boolean enabled, boolean wifi) {
        if(saving)return Decision.SAVING;
        if(active)return audio==activeAudio?Decision.STOP:Decision.BUSY;
        if(!supports(url))return Decision.NO_SOURCE;
        if(!enabled)return Decision.DISABLED;
        if(!wifi)return Decision.WIFI_REQUIRED;
        return audio?Decision.START_AUDIO:Decision.START_VIDEO;
    }
}
