#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
mkdir -p fullscreen-evidence
server=''
finish(){
  adb exec-out screencap -p > fullscreen-evidence/final.png 2>/dev/null || true
  adb logcat -d -v threadtime > fullscreen-evidence/logcat.txt 2>/dev/null || true
  adb shell dumpsys notification --noredact > fullscreen-evidence/notifications.txt 2>/dev/null || true
  [ -z "$server" ] || kill "$server" 2>/dev/null || true
}
trap finish EXIT
adb root || true
adb wait-for-device
[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1 ] || { echo EMULATOR_REQUIRED; exit 2; }
adb install -r work/church_tv_mod_pip_background_recording.apk
adb shell pm clear "$PKG" >/dev/null
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
python3 church-tv-mod/qa6_continuous_stream.py --sample hls/sample.ts --port 8765 > fullscreen-evidence/server.log 2>&1 &
server=$!
for n in $(seq 1 30); do curl -fsS --max-time 2 http://127.0.0.1:8765/live.m3u8 >/dev/null && break; sleep 1; done
curl -fsS --max-time 2 http://127.0.0.1:8765/live.m3u8 >/dev/null
adb reverse tcp:8765 tcp:8765
adb logcat -c
ui(){
  adb shell uiautomator dump /sdcard/fullscreen-qa.xml >/dev/null 2>&1
  adb exec-out cat /sdcard/fullscreen-qa.xml > fullscreen-evidence/ui.xml
}
coords(){
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
try: root=ET.parse('fullscreen-evidence/ui.xml').getroot()
except Exception: sys.exit(0)
for n in root.iter('node'):
    if sys.argv[1] in (n.get('text',''),n.get('content-desc','')):
        b=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
        if len(b)==4 and b[2]>b[0] and b[3]>b[1] and n.get('enabled')=='true':
            print((b[0]+b[2])//2,(b[1]+b[3])//2);break
PY
}
wait_for(){
  local label="$1" found=''
  for n in $(seq 1 25); do
    ui || true;found="$(coords "$label")";[ -n "$found" ] && { echo "$found"; return; };sleep 1
  done
  echo "CONTROL_NOT_FOUND $label" >&2;return 1
}
tap(){ local at;at="$(wait_for "$1")";adb shell input tap $at; }
adb shell am start -n "$PKG/com.church.recordmod.MobilePlayerActivity" --es liveUrl http://127.0.0.1:8765/live.m3u8 >/dev/null
wait_for '전체화면으로 보기' >/dev/null
tap '전체화면으로 보기'
sleep 2
ui || true
if [ -n "$(coords '확인')" ]; then tap '확인'; fi
sleep 1
wait_for '전체화면 나가기' >/dev/null
adb exec-out screencap -p > fullscreen-evidence/fullscreen.png
echo FULLSCREEN_OPEN_PASS
tap '음성 녹음 시작 또는 중지'
for n in $(seq 1 45); do
 adb shell dumpsys notification --noredact > fullscreen-evidence/current.txt
 if grep -q '음성 녹음 중' fullscreen-evidence/current.txt; then break; fi
 sleep 1
done
grep -q '음성 녹음 중' fullscreen-evidence/current.txt
sleep 12
adb shell dumpsys notification --noredact > fullscreen-evidence/timer.txt
grep -qE '[0-9]{2}:[0-9]{2}:[0-9]{2} 경과' fullscreen-evidence/timer.txt || { echo ACTIVE_RECORD_TIMER_MISSING;exit 3; }
echo ACTIVE_RECORD_TIMER_PASS
adb shell input keyevent 4
sleep 2
wait_for '전체화면으로 보기' >/dev/null
adb shell dumpsys activity services "$PKG" > fullscreen-evidence/services.txt
grep -q 'RecordingService' fullscreen-evidence/services.txt || { echo RECORDING_STOPPED_ON_EXIT;exit 4; }
echo FULLSCREEN_EXIT_RECORDING_CONTINUES_PASS
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" -a com.church.recordmod.REC_STOP >/dev/null
for n in $(seq 1 50); do
 adb shell dumpsys notification --noredact > fullscreen-evidence/saved.txt
 if grep -q '녹음 저장 완료' fullscreen-evidence/saved.txt; then break; fi
 sleep 1
done
grep -q '녹음 저장 완료' fullscreen-evidence/saved.txt || { echo AUDIO_SAVE_NOT_CONFIRMED;exit 5; }
echo AUDIO_SAVE_PASS
adb logcat -d -v threadtime > fullscreen-evidence/logcat.txt
if grep -A 20 'FATAL EXCEPTION' fullscreen-evidence/logcat.txt | grep -q "$PKG"; then echo APP_CRASH_FOUND;exit 6;fi
