package com.church.recordmod;
public final class PlaybackSourceTest {
    public static void main(String[] args){
        if(!"liveUrl".equals(PlaybackSource.recordingPlayerExtra(true)))
            throw new AssertionError("Live recording notification must reopen a live player");
        if(!"bannerUrl".equals(PlaybackSource.recordingPlayerExtra(false)))
            throw new AssertionError("Recorded replay notification must reopen a replay player");
        if(!PlaybackSource.supported("https://example.org/a.m3u8")||
           !PlaybackSource.supported("http://127.0.0.1/a.mp4")||
           !PlaybackSource.supported("content://media/external/video/media/14")||
           !PlaybackSource.supported("https://example.org/주일 영상.mp4")||
           PlaybackSource.supported("file:///private/secret")||
           PlaybackSource.supported("javascript:alert(1)")||
           PlaybackSource.supported(null))throw new AssertionError("playback source validation");
        if(!PlaybackSource.isSaved("content://media/external/video/media/14")||
           PlaybackSource.isSaved("https://example.org/live"))throw new AssertionError("source type");
        System.out.println("PLAYBACK_SOURCE_PASS");
    }
}
