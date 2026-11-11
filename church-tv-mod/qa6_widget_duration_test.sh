#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
URL=http://10.0.2.2:8765/live.m3u8
APK=testapk/church_tv_mod_pip_background_recording.apk

python3 church-tv-mod/qa6_continuous_stream.py --sample hls/sample.ts --port 8765 > qa6-hls.log 2>&1 &
FEED_PID=$!
trap 'kill "$FEED_PID" 2>/dev/null || true' EXIT
for n in $(seq 1 30);do
  if curl -fsS --max-time 2 http://127.0.0.1:8765/live.m3u8 > qa6-playlist.m3u8;then break;fi
  sleep 1
done
test -s qa6-playlist.m3u8
grep -q '#EXTM3U' qa6-playlist.m3u8
echo QA6_HLS_SERVER_READY

adb root || true
adb wait-for-device
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true
adb shell am start -n "$PKG/com.church.recordmod.WidgetDurationActivity"
sleep 5
adb shell uiautomator dump /sdcard/qa6-widget-editor.xml >/dev/null
adb exec-out cat /sdcard/qa6-widget-editor.xml > qa6-widget-editor.xml
grep -q '실제 녹화 길이' qa6-widget-editor.xml
grep -q '방송이 시작되기를 기다리는 시간' qa6-widget-editor.xml
adb exec-out screencap -p > qa6-widget-editor.png
echo QA6_WIDGET_EDITOR_SCREEN_PASS

# Select the first numeric field and save a truly custom duration.
python3 - <<'PY' > qa6-edit-coords.txt
import xml.etree.ElementTree as ET,re
root=ET.parse('qa6-widget-editor.xml').getroot()
for n in root.iter('node'):
    if n.get('class')=='android.widget.EditText':
        c=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
        if len(c)==4:
            print((c[0]+c[2])//2,(c[1]+c[3])//2)
            break
PY
test "$(wc -w < qa6-edit-coords.txt)" -eq 2
adb shell input tap $(cat qa6-edit-coords.txt)
sleep 2
adb shell input keyevent 123
adb shell input keyevent 67
adb shell input text 17
sleep 1
adb shell input keyevent 4 || true
adb shell uiautomator dump /sdcard/qa6-widget-editor2.xml >/dev/null || true
adb exec-out cat /sdcard/qa6-widget-editor2.xml > qa6-widget-editor2.xml
python3 - <<'PY' > qa6-save-coords.txt
import xml.etree.ElementTree as ET,re
root=ET.parse('qa6-widget-editor2.xml').getroot()
for n in root.iter('node'):
    if '위젯 녹화시간 저장' in n.get('text',''):
        c=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
        if len(c)==4:print((c[0]+c[2])//2,(c[1]+c[3])//2);break
PY
test "$(wc -w < qa6-save-coords.txt)" -eq 2
adb shell input tap $(cat qa6-save-coords.txt)
sleep 2
adb exec-out cat "/data/data/$PKG/shared_prefs/church_tv_user_options_v3.xml" > qa6-saved-prefs.xml || true
grep -E 'name="widget_duration_minutes" value="17"' qa6-saved-prefs.xml
echo QA6_CUSTOM_17_MINUTES_SAVED_PASS

# Change 17 -> 0 (no app-defined auto-stop) via the user-facing editor.
adb shell am start -n "$PKG/com.church.recordmod.WidgetDurationActivity"
sleep 3
adb shell uiautomator dump /sdcard/qa6-widget-editor.xml >/dev/null
adb exec-out cat /sdcard/qa6-widget-editor.xml > qa6-widget-editor.xml
python3 - <<'PY' > qa6-edit-coords.txt
import xml.etree.ElementTree as ET,re
root=ET.parse('qa6-widget-editor.xml').getroot()
for n in root.iter('node'):
    if n.get('class')=='android.widget.EditText':
        c=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
        if len(c)==4:print((c[0]+c[2])//2,(c[1]+c[3])//2);break
PY
adb shell input tap $(cat qa6-edit-coords.txt)
sleep 2
adb shell input keyevent 123
adb shell input keyevent 67
adb shell input keyevent 67
adb shell input text 0
sleep 1
adb shell input keyevent 4 || true
adb shell uiautomator dump /sdcard/qa6-widget-editor2.xml >/dev/null
adb exec-out cat /sdcard/qa6-widget-editor2.xml > qa6-widget-editor2.xml
python3 - <<'PY' > qa6-save-coords.txt
import xml.etree.ElementTree as ET,re
root=ET.parse('qa6-widget-editor2.xml').getroot()
for n in root.iter('node'):
    if '위젯 녹화시간 저장' in n.get('text',''):
        c=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
        if len(c)==4:print((c[0]+c[2])//2,(c[1]+c[3])//2);break
PY
adb shell input tap $(cat qa6-save-coords.txt)
sleep 2
adb exec-out cat "/data/data/$PKG/shared_prefs/church_tv_user_options_v3.xml" > qa6-zero-prefs.xml
grep -E 'name="widget_duration_minutes" value="0"' qa6-zero-prefs.xml
echo QA6_ZERO_UNLIMITED_SAVED_PASS

# Directly exercise the EXACT duration extra sent by ChurchQuickWidget.
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
    -a com.church.recordmod.REC_START \
    --es record_url "$URL" --es record_mode video --ei widget_duration_minutes 0
adb shell input keyevent 26
sleep 15
adb shell dumpsys activity services > qa6-unlimited-services.txt || true
adb logcat -d -v brief > qa6-unlimited-logcat.txt
grep -F 'WIDGET_RECORD_STOP_POLICY unlimited' qa6-unlimited-logcat.txt
grep -F 'RecordingService' qa6-unlimited-services.txt > /dev/null
echo QA6_ZERO_NO_AUTOSTOP_WHILE_SCREEN_LOCKED_PASS
adb shell input keyevent 26
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" \
    -a com.church.recordmod.REC_STOP || true
for n in $(seq 1 30);do
  if ! adb shell dumpsys activity services | grep -q 'RecordingService';then break;fi
  sleep 2
done

# One-minute custom duration must end itself (not the live-start wait timer).
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
    -a com.church.recordmod.REC_START \
    --es record_url "$URL" --es record_mode video --ei widget_duration_minutes 1
adb shell input keyevent 26
sleep 67
for n in $(seq 1 15);do
  if ! adb shell dumpsys activity services | grep -q 'RecordingService';then break;fi
  sleep 2
done
adb shell dumpsys activity services > qa6-timed-services.txt || true
adb logcat -d -v brief > qa6-timed-logcat.txt
grep -F 'WIDGET_RECORD_STOP_POLICY min=1' qa6-timed-logcat.txt
if grep -F 'RecordingService' qa6-timed-services.txt >/dev/null;then
   echo 'QA6_TIMED_RECORDER_STILL_RUNNING_AFTER_69_SECONDS'
   exit 81
fi
echo QA6_ONE_MINUTE_AUTO_STOP_PASS
adb shell input keyevent 26
adb shell 'find /sdcard/Movies -type f \( -name "*.mp4" -o -name "*.m2ts" -o -name "*.ts" \)' > qa6-saved-files.txt || true
cat qa6-saved-files.txt
test -s qa6-saved-files.txt
saved="$(head -n1 qa6-saved-files.txt | tr -d '\r')"
adb pull "$saved" qa6-saved-video.bin
test "$(stat -c %s qa6-saved-video.bin)" -gt 4096
ffprobe -v error -show_entries stream=codec_type,codec_name -show_entries format=format_name,duration,size -of json qa6-saved-video.bin > qa6-saved-ffprobe.json
cat qa6-saved-ffprobe.json
python3 - <<'PY'
import json
data=json.load(open('qa6-saved-ffprobe.json'))
assert data.get('streams'),"Saved recording has no playable media stream"
assert any(s.get('codec_type')=='video' for s in data['streams']),"Saved video stream missing"
print('QA6_SAVED_VIDEO_DECODABLE_PASS',data.get('format',{}).get('format_name'))
PY
adb logcat -d -v threadtime > qa6-final-logcat.txt
if grep -A 30 'FATAL EXCEPTION' qa6-final-logcat.txt | grep -q "$PKG";then
  echo QA6_APP_CRASH_FOUND
  exit 82
fi
echo QA6_WIDGET_DURATION_E2E_PASS
