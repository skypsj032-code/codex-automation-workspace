#!/usr/bin/env bash
set -euo pipefail
# Runs only on a disposable Android emulator with the QA HLS server on port 8765.
PKG=yonsei_church.yonsei.tv.mod
APK=qa-apk/church_tv_mod_pip_background_recording.apk
adb root || true
adb wait-for-device
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb reverse tcp:8765 tcp:8765
python3 church-tv-mod/qa6_continuous_stream.py --sample hls/sample.ts --port 8765 > qa13-server.log 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
for n in $(seq 1 30);do
  curl -fsS http://127.0.0.1:8765/live.m3u8 >/dev/null 2>&1 && break
  sleep 1
done
adb shell 'rm -rf "/sdcard/Movies/연세중앙교회 녹화"; mkdir -p /sdcard/Movies; printf blocked > "/sdcard/Movies/연세중앙교회 녹화"'
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
  -a com.church.recordmod.REC_START --es record_url http://127.0.0.1:8765/live.m3u8 \
  --es record_mode video --ei widget_duration_minutes 0
sleep 15
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" -a com.church.recordmod.REC_STOP || true
for n in $(seq 1 50);do
  if ! adb shell dumpsys activity services | grep -q 'RecordingService';then break;fi
  sleep 2
done
adb shell "find /sdcard/Android/data/$PKG/files -type f -name 'capture_video_*' -size +512c" > qa13-preserved.txt
grep -q 'capture_video_' qa13-preserved.txt || { echo QA13_CAPTURE_NOT_PRESERVED;exit 61; }
adb shell dumpsys notification --noredact > qa13-notification.txt
grep -q '복구' qa13-notification.txt || { echo QA13_NO_RECOVERY_NOTICE;exit 62; }
adb shell 'rm -f "/sdcard/Movies/연세중앙교회 녹화"'
adb shell am start -n "$PKG/com.church.recordmod.RecordingLibraryActivity"
sleep 3
adb shell uiautomator dump /sdcard/qa13-library.xml >/dev/null
adb exec-out cat /sdcard/qa13-library.xml > qa13-library.xml
grep -q '복구' qa13-library.xml || { echo QA13_RECOVERY_NOT_VISIBLE;exit 63; }
tap_text(){
  local wanted="$1" coords
  adb shell uiautomator dump /sdcard/qa13-current.xml >/dev/null
  adb exec-out cat /sdcard/qa13-current.xml > qa13-current.xml
  coords=$(python3 - "$wanted" <<'PY'
import re, sys, xml.etree.ElementTree as ET
needle = sys.argv[1]
for node in ET.parse('qa13-current.xml').iter('node'):
    if needle in node.attrib.get('text',''):
        bounds = [int(v) for v in re.findall(r'\d+',node.attrib.get('bounds',''))]
        if len(bounds)==4:
            print((bounds[0]+bounds[2])//2,(bounds[1]+bounds[3])//2)
            break
PY
  )
  test -n "$coords" || { echo "QA13_UI_ELEMENT_MISSING: $wanted";exit 64; }
  adb shell input tap $coords
  sleep 2
}
tap_text '복구하기'
tap_text '영상 녹화'
tap_text '다시 저장'
for n in $(seq 1 30);do
  adb shell uiautomator dump /sdcard/qa13-done.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/qa13-done.xml > qa13-done.xml 2>/dev/null || true
  grep -q '녹화 원본을 저장했어요' qa13-done.xml && break
  sleep 2
done
grep -q '녹화 원본을 저장했어요' qa13-done.xml || { echo QA13_RESTORE_FAILED;exit 65; }
adb shell "find /sdcard/Android/data/$PKG/files -type f -name 'capture_video_*' -size +512c" > qa13-after.txt
if grep -q 'capture_video_' qa13-after.txt;then echo QA13_RAW_NOT_CLEANED_AFTER_SUCCESS;exit 66;fi
adb shell 'find "/sdcard/Movies/연세중앙교회 녹화" -type f' | tr -d '\r' > qa13-output-path.txt
test -s qa13-output-path.txt || { echo QA13_RESTORED_OUTPUT_MISSING;exit 67; }
adb pull "$(head -1 qa13-output-path.txt)" qa13-restored.mp4 >/dev/null
ffprobe -v error -show_entries stream=codec_type -of csv=p=0 qa13-restored.mp4 > qa13-streams.txt
grep -q '^video$' qa13-streams.txt && grep -q '^audio$' qa13-streams.txt || {
  echo QA13_RESTORED_TRACKS_MISSING;exit 68;
}
echo QA13_PRESERVE_RESTORE_AND_TRACKS_PASS
