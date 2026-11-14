package com.church.recordmod;

public final class RecordingProgressTest {
    private static void equal(String expected,String actual){
        if(!expected.equals(actual))throw new AssertionError("Expected ["+expected+"] but got ["+actual+"]");
    }
    public static void main(String[] args){
        equal("방송 연결 중",RecordingProgress.status("방송 연결 중",0,60000,0,true,false));
        equal("음성 녹음 중 · 00:01:01 · 1.0 MB",
            RecordingProgress.status("음성 녹음 중",1000,62000,1048576,true,false));
        equal("영상 녹화 중 · 00:00:00 · 0.5 MB",
            RecordingProgress.status("영상 녹화 중",1000,500,524288,true,false));
        equal("음성 파일 저장 중",
            RecordingProgress.status("음성 파일 저장 중",1000,62000,1048576,true,true));
        equal("저장 완료",
            RecordingProgress.status("저장 완료",1000,62000,1048576,false,false));
        System.out.println("RECORDING_PROGRESS_PASS");
    }
}
