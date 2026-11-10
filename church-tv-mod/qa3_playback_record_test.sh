#!/usr/bin/env bash
set -uo pipefail
PKG="yonsei_church.yonsei.tv.mod"
URL="http://10.0.2.2:8765/live.m3u8"

# Serve media from the SAME runner step as the emulator. GitHub may kill
# background processes between steps, causing misleading recording failures.
nohup python3 -m http.server 8765 --bind 0.0.0.0 --directory hls > qa3-http.log 2>&1 </dev/null &
SERVER_PID=$!
trap 'kill "$SERVER_PID" 2>/dev/null || true' EXIT
for i in $(seq 1 20); do
  if curl -fsS http://127.0.0.1:8765/live.m3u8 > qa3-playlist.txt; then break; fi
  sleep 1
done
if [ ! -s qa3-playlist.txt ]; then echo 'FAIL_LOCAL_HTTP_SERVER';exit 71;fi
echo 'PASS_LOCAL_HTTP_SERVER'

adb root || true
adb wait-for-device
adb install -r mobile-apk/church_tv_mod_pip_background_recording.apk || exit 72
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true

echo '=== QA3 FOREGROUND MEDIA SESSION ==='
adb shell am start -n "$PKG/com.church.recordmod.MobilePlayerActivity" --es bannerUrl "$URL"
sleep 12
adb shell dumpsys activity services > qa3-services-start.txt || true
adb logcat -d -v brief > qa3-logcat-start.txt
grep -E 'ChurchSession.*SESSION_' qa3-logcat-start.txt | tail -15 || true
adb shell uiautomator dump /sdcard/qa3-player.xml >/dev/null || true
adb shell cat /sdcard/qa3-player.xml > qa3-player.xml || true
adb exec-out screencap -p > qa3-player.png
if ! grep -q '재생/정지' qa3-player.xml; then echo 'WARN_PLAYER_UI_MISSING';fi

echo '=== QA3 BACK -> IN-APP HOME MINI PLAYER ==='
adb shell input keyevent 4
sleep 6
adb shell dumpsys activity activities > qa3-after-back.txt || true
adb shell dumpsys activity services > qa3-services-after-back.txt || true
adb exec-out screencap -p > qa3-mini-home.png
adb logcat -d -v brief > qa3-logcat-after-back.txt
grep -E 'ChurchSession.*(SESSION_|USER_)' qa3-logcat-after-back.txt | tail -18 || true
grep -E 'PlaybackSessionService|mPictureInPictureMode|pinned|PiP' qa3-after-back.txt qa3-services-after-back.txt | head -25 || true

echo '=== QA3 OTHER APP MINI PLAYER ==='
adb shell am start -a android.settings.SETTINGS >/dev/null || true
sleep 3
adb exec-out screencap -p > qa3-mini-other-app.png
adb shell dumpsys activity services > qa3-services-other-app.txt || true

echo '=== QA3 SCREEN LOCK WITHOUT USER PAUSE ==='
adb shell input keyevent 26
sleep 7
adb shell dumpsys activity services > qa3-services-screen-off.txt || true
adb logcat -d -v brief > qa3-logcat-screen-off.txt
adb shell input keyevent 26
sleep 2
echo '=== QA3 NO UNEXPECTED STOP ASSERTIONS ==='
python3 - <<'PY'
from pathlib import Path
text=Path('qa3-logcat-screen-off.txt').read_text(errors='replace')
started=text.count('SESSION_START one foreground media player')
prepared=text.count('SESSION_READY player prepared')
pauses=text.count('USER_PAUSE pressed')
stops=text.count('USER_STOP pressed')
services=Path('qa3-services-screen-off.txt').read_text(errors='replace')
print('SESSION_COUNTS',dict(started=started,prepared=prepared,user_pauses=pauses,user_stops=stops,service_alive='PlaybackSessionService' in services))
Path('qa3-session-check.txt').write_text(f'start={started}, ready={prepared}, pause={pauses}, stop={stops}, alive={("PlaybackSessionService" in services)}\n')
if started<1 or pauses!=0 or stops!=0 or 'PlaybackSessionService' not in services:
  print('QA3_CONTINUITY_FAIL')
else:
  print('QA3_CONTINUITY_PASS')
PY

echo '=== QA3 RECORDING: STOP FROM DRAWER AND OPEN FINISHED FILE ==='
adb shell am start -n "$PKG/com.church.recordmod.MobilePlayerActivity" --es bannerUrl "$URL" >/dev/null
sleep 2
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
 -a com.church.recordmod.REC_START --es record_url "$URL" --es record_mode video
sleep 6

adb shell cmd statusbar expand-notifications || true
sleep 2
adb shell uiautomator dump /sdcard/qa3-drawer.xml >/dev/null || true
adb shell cat /sdcard/qa3-drawer.xml > qa3-drawer.xml || true
python3 - <<'PY' > qa3-stop-tap.txt
import xml.etree.ElementTree as ET,re
try:
 r=ET.parse('qa3-drawer.xml').getroot()
 for n in r.iter('node'):
  if n.get('text','')=='녹화 중지':
   k=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
   if len(k)==4:print((k[0]+k[2])//2,(k[1]+k[3])//2);break
except Exception as e:print('NOT_FOUND')
PY
if [ "$(wc -w < qa3-stop-tap.txt)" = "2" ];then
  echo "TAPPING RECORD STOP ON NOTIFICATION"
  adb shell input tap $(cat qa3-stop-tap.txt)
else
  echo 'NOTIFICATION_STOP_BUTTON_NOT_FOUND; using exact service action'
  adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" -a com.church.recordmod.REC_STOP
fi
adb shell cmd statusbar collapse || true
sleep 15
adb shell find /sdcard/Movies -type f \( -name '*.mp4' -o -name '*.ts' \) > qa3-files-video.txt || true
cat qa3-files-video.txt
adb shell dumpsys notification --noredact > qa3-notifications-after-stop.txt || true
grep -E '녹화 저장 완료|RecordedMediaActivity|저장한 파일 열기|녹화 저장 오류' qa3-notifications-after-stop.txt | head -25 || true
if [ -s qa3-files-video.txt ];then
  path=$(head -n1 qa3-files-video.txt | tr -d '\r')
  adb pull "$path" qa3-recorded-video.bin >/dev/null
  ffprobe -v error -show_entries format=format_name,duration,size -show_entries stream=codec_type,codec_name -of json qa3-recorded-video.bin > qa3-recorded-video.json || true
  cat qa3-recorded-video.json
fi

echo '=== QA3 TAP COMPLETED NOTIFICATION ==='
adb shell cmd statusbar expand-notifications || true
sleep 2
adb shell uiautomator dump /sdcard/qa3-complete.xml >/dev/null || true
adb shell cat /sdcard/qa3-complete.xml > qa3-complete.xml || true
python3 - <<'PY' > qa3-complete-tap.txt
import xml.etree.ElementTree as ET,re
try:
 r=ET.parse('qa3-complete.xml').getroot()
 for n in r.iter('node'):
  if '녹화 저장 완료' in n.get('text',''):
   k=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
   if len(k)==4:print((k[0]+k[2])//2,(k[1]+k[3])//2);break
except Exception:pass
PY
if [ "$(wc -w < qa3-complete-tap.txt)" = "2" ];then
  echo 'TAPPING COMPLETED RECORDING NOTIFICATION'
  adb shell input tap $(cat qa3-complete-tap.txt)
  sleep 5
  adb shell dumpsys activity activities > qa3-after-final-tap.txt || true
  adb exec-out screencap -p > qa3-recorded-open.png
  grep -E 'RecordedMediaActivity|topResumedActivity' qa3-after-final-tap.txt | head -18 || true
else
  echo 'FINISHED_RESULT_NOTIFICATION_NOT_FOUND'
fi

echo '=== QA3 LOGS ==='
adb logcat -d -v threadtime > qa3-full-logcat.txt
grep -E 'FATAL EXCEPTION|ChurchRecorder|ChurchSession|RecordingService|MediaExtractor|MediaMuxer' qa3-full-logcat.txt | tail -55 || true
echo QA3_TEST_SCRIPT_FINISHED
