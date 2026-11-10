#!/usr/bin/env bash
set -uo pipefail
PKG=yonsei_church.yonsei.tv.mod
URL='https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8'
adb root || true
adb wait-for-device
adb install -r qa3-apk/church_tv_mod_pip_background_recording.apk || exit 1
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true
adb shell am start -n "$PKG/com.church.recordmod.MobilePlayerActivity" --es bannerUrl "$URL"
sleep 5
echo START_VIDEO_RECORDING
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" -a com.church.recordmod.REC_START --es record_url "$URL" --es record_mode video
sleep 7
adb shell cmd statusbar expand-notifications || true
sleep 3
adb shell uiautomator dump /sdcard/qa3-rec-ongoing.xml >/dev/null || true
adb shell cat /sdcard/qa3-rec-ongoing.xml > qa3-rec-ongoing.xml || true
adb shell dumpsys notification --noredact > qa3-notif-during.txt || true
echo STOP_RECORDING
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" -a com.church.recordmod.REC_STOP
adb shell cmd statusbar collapse || true
for i in $(seq 1 14);do
 sleep 3
 adb shell find '/sdcard/Movies' -type f \( -name '*.mp4' -o -name '*.ts' \) > qa3-rec-files.txt 2>/dev/null || true
 if [[ -s qa3-rec-files.txt ]];then break;fi
done
echo RECORDED_FILES
cat qa3-rec-files.txt
adb shell dumpsys notification --noredact > qa3-notif-final.txt || true
grep -E 'RecordedMediaActivity|녹화 저장 완료|저장한 파일 열기|녹화 저장 오류' qa3-notif-final.txt | tail -35 || true
if [ -s qa3-rec-files.txt ];then
 f="$(head -n1 qa3-rec-files.txt | tr -d '\r')"
 adb pull "$f" qa3-recorded-video.dat || true
 python3 - <<'PY'
from pathlib import Path
p=Path('qa3-recorded-video.dat')
if p.exists():
 s=p.read_bytes()
 print('RECORDED_FILE_BYTES',len(s),'HEADER',s[:20].hex())
 if len(s)>12 and s[4:8] == b'ftyp':print('QA3_VALID_MP4_CONTAINER_HEADER')
 elif len(s)>188 and s[0]==0x47:print('QA3_VALID_TS_CONTAINER_HEADER')
 else:print('QA3_UNKNOWN_CONTAINER')
PY
fi
echo TAP_RESULT_NOTIFICATION
adb shell cmd statusbar expand-notifications || true
sleep 3
adb shell uiautomator dump /sdcard/qa3-rec-complete.xml >/dev/null || true
adb shell cat /sdcard/qa3-rec-complete.xml > qa3-rec-complete.xml || true
python3 - <<'PY' > qa3-rec-click.txt
from xml.etree import ElementTree as ET
import re
try:
 root=ET.parse('qa3-rec-complete.xml').getroot()
 for n in root.iter('node'):
  label=n.get('text','')+' '+n.get('content-desc','')
  if '녹화 저장 완료' in label or '저장한 파일 열기' in label:
   k=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
   if len(k)==4 and k[2]>k[0] and k[3]>k[1]:
    print((k[0]+k[2])//2,(k[1]+k[3])//2)
    break
except Exception:pass
PY
if [ "$(wc -w < qa3-rec-click.txt)" = 2 ];then
 adb shell input tap $(cat qa3-rec-click.txt)
 sleep 6
 adb exec-out screencap -p > qa3-recorded-open.png
 adb shell dumpsys activity activities > qa3-result-activity.txt || true
 grep 'RecordedMediaActivity' qa3-result-activity.txt | head -12 || true
else
 echo 'Result notification UI text not accessible, inspect dumpsys notification.'
fi
adb logcat -d -v threadtime > qa3-rec-logcat.txt
grep -E 'FATAL EXCEPTION|RecordingService|MediaExtractor|MediaMuxer|녹화 저장 오류' qa3-rec-logcat.txt | tail -55 || true
echo QA3_RECORDING_DIRECT_TEST_FINISHED
