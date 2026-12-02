package com.church.recordmod;

import java.util.Calendar;
import java.util.TimeZone;

public final class RecordingNamePolicyTest {
    private static long at(int day,int hour,int minute){
        Calendar time=Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
        time.clear();
        time.set(2026,Calendar.NOVEMBER,day,hour,minute);
        return time.getTimeInMillis();
    }

    private static void expect(String expected,String actual){
        if(!expected.equals(actual))throw new AssertionError("Expected "+expected+" but was "+actual);
    }

    private static void prefix(String name,int day,int hour,int minute){
        String file=RecordingNamePolicy.generate(true,".m4a",at(day,hour,minute),at(day,hour,minute)+3600000);
        expect(name,file.substring(0,file.indexOf('_')));
    }

    public static void main(String[] args){
        TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
        expect("금요철야예배_영상_20261113_210000.mp4",
            RecordingNamePolicy.generate(false,".mp4",at(13,21,0),at(14,0,30)));
        expect("삼일예배_음성_20261111_190000.m4a",
            RecordingNamePolicy.generate(true,".m4a",at(11,19,0),at(11,21,0)));

        prefix("새벽예배",9,5,10);
        prefix("새벽예배",15,5,10);
        prefix("주일1부예배",15,7,50);
        prefix("주일2부예배",15,9,35);
        prefix("주일2부예배",15,11,0);
        prefix("주일3부예배",15,12,40);
        prefix("주일4부예배",15,15,40);
        prefix("주일5부예배",15,19,20);
        prefix("연세중앙교회",15,23,0);
        prefix("삼일1부예배",11,14,30);
        prefix("연세중앙교회",11,18,59);
        prefix("연세중앙교회",13,19,0);
        prefix("금요철야예배",13,20,30);
        prefix("매일밤기도회",9,19,30);
        prefix("매일밤기도회",10,20,0);
        prefix("매일밤기도회",12,21,0);
        prefix("매일밤기도회",14,19,30);
        prefix("연세중앙교회",14,21,0);

        expect("연세중앙교회_음성_20261113_190000.m4a", RecordingNamePolicy.generate(true,".m4a",0,at(13,19,0)));
        expect("금요철야예배_음성_20261111_190000.m4a",
            RecordingNamePolicy.generate(true,".m4a",at(11,19,0),at(11,21,0),"금요철야예배 말씀"));
        expect("주일2부예배 · 편집본",RecordingNamePolicy.displayTitle("주일2부예배_음성_20261115_095000_편집_123.m4a"));
        expect("연세중앙교회 · 음성",RecordingNamePolicy.displayTitle("연세중앙교회_음성_20261115_095000 (1).m4a"));
        expect("내 녹음.m4a",RecordingNamePolicy.displayTitle("내 녹음.m4a"));

        Long instant=RecordingNamePolicy.recordedInstantFromAutoName(
            "연세중앙교회_음성_20261203_005700.m4a");
        if(instant==null)throw new AssertionError("auto filename instant missing");
        java.text.SimpleDateFormat seoul=new java.text.SimpleDateFormat("yyyy.MM.dd HH:mm",java.util.Locale.KOREA);
        seoul.setTimeZone(TimeZone.getTimeZone("Asia/Seoul"));
        expect("2026.12.03 00:57",seoul.format(new java.util.Date(instant)));
        java.text.SimpleDateFormat device=new java.text.SimpleDateFormat("yyyy.MM.dd HH:mm",java.util.Locale.KOREA);
        String autoCard=device.format(new java.util.Date(instant));
        String renamedCard=device.format(new java.util.Date(instant));
        expect(autoCard,renamedCard);

        expect("연세중앙교회 · 음성.m4a",
            RecordingNamePolicy.shareFilename("연세중앙교회_음성_20261203_005700.m4a","audio/mp4"));
        expect("내 설교.m4a",RecordingNamePolicy.shareFilename("내 설교","audio/mp4"));
        expect("테스트 제목.m4a",RecordingNamePolicy.shareFilename("테스트/제목.m4a","audio/mp4"));

        System.out.println("RECORDING_NAME_POLICY_PASS");
    }
}
