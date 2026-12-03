package com.church.recordmod;

/** Duration limits for foreground recording (JVM-testable). */
final class RecordingLimitPolicy {
    private RecordingLimitPolicy() {}

  static int resolveMinutes(boolean scheduled,boolean fromQuickWidget,int widgetConfigured,
                                boolean audio,int audioMinutes,int globalWidgetMinutes){
        if(scheduled)return 0;
        if(fromQuickWidget)return Math.max(0,widgetConfigured);
        if(audio)return Math.max(0,audioMinutes);
        return Math.max(0,globalWidgetMinutes);
    }

  static long deadlineElapsed(long startedElapsed,int limitMinutes){
        if(limitMinutes<=0||startedElapsed<0)return 0L;
        return startedElapsed+(long)limitMinutes*60_000L;
    }

    static long remainingMillis(long deadlineElapsed,long nowElapsed,long deadlineWall,long nowWall){
        if(deadlineElapsed>0)return Math.max(0L,deadlineElapsed-nowElapsed);
        if(deadlineWall>0)return Math.max(0L,deadlineWall-nowWall);
        return Long.MAX_VALUE;
    }
}
