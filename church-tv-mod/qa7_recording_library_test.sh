#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK="qa7-apk/church_tv_mod_pip_background_recording.apk"
URL="http://10.0.2.2:8765/live.m3u8"
python3 church-tv-mod/qa6_continuous_stream.py --sample hls/sample.ts --port 8765 > qa7-server.log 2>&1 &
FEED=$!
trap 'kill "$FEED" 2>/dev/null || true' EXIT
for n in $(seq 1 30);do
  if curl --silent -fsS "http://127.0.0.1:8765/live.m3u8" > qa7-test-playlist.txt;then break;fi
  sleep 1
done
grep -q '#EXTM3U' qa7-test-playlist.txt

adb root || true
adb wait-for-device
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true

echo "QA7: Starting a test recording through app foreground service"
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
    -a com.church.recordmod.REC_START --es record_url "$URL" \
    --es record_mode video --ei widget_duration_minutes 0
sleep 16
adb logcat -d -v brief > qa7-start-logcat.txt
grep -F 'WIDGET_RECORD_STOP_POLICY unlimited' qa7-start-logcat.txt
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" \
    -a com.church.recordmod.REC_STOP || true

echo "QA7: Poll for saved completed recording file"
for n in $(seq 1 35);do
  adb shell 'find /sdcard/Movies -type f \( -name "*.mp4" -o -name "*.m2ts" -o -name "*.ts" \)' > qa7-recorded-files.txt 2>/dev/null || true
  if [ -s qa7-recorded-files.txt ] && ! adb shell dumpsys activity services | grep -q 'RecordingService';then break;fi
  sleep 2
done
cat qa7-recorded-files.txt
test -s qa7-recorded-files.txt
recorded=$(head -n1 qa7-recorded-files.txt | tr -d '\r')
adb pull "$recorded" qa7-recorded.bin >/dev/null
ffprobe -v error -show_entries format=format_name,duration,size \
   -show_entries stream=codec_type,codec_name -of json qa7-recorded.bin > qa7-recorded-ffprobe.json
python3 - <<'PY'
import json
data=json.load(open('qa7-recorded-ffprobe.json'))
assert any(x.get('codec_type')=='video' for x in data.get('streams',[])),data
print('QA7_SAVED_VIDEO_DECODABLE_PASS',data.get('format',{}))
PY

echo "QA7: Verify the app's library MediaStore query sees the exact owned recording"
adb shell am start -n "$PKG/com.church.recordmod.RecordingLibraryActivity"
sleep 5
for n in $(seq 1 5);do
  adb shell uiautomator dump /sdcard/qa7-library.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/qa7-library.xml > qa7-library.xml || true
  if grep -q '녹화 보관함' qa7-library.xml;then break;fi
  sleep 2
done
adb exec-out screencap -p > qa7-library.png
adb shell dumpsys activity activities > qa7-activities.txt
adb logcat -d -v threadtime > qa7-full-logcat.txt
python3 - <<'PY'
from pathlib import Path
from xml.etree import ElementTree as ET
src=Path('qa7-library.xml')
assert src.exists()
r=ET.parse(src).getroot()
texts=[x.attrib.get('text','') for x in r.iter('node')]
for s in texts:
 if s and ('녹화' in s or '재생' in s or '공유' in s or '삭제' in s):print('LIBRARY_VIEW',s[:145])
assert any('연세중앙교회_영상_' in s for s in texts), 'Saved video missing from MediaStore library'
assert any(x.attrib.get('content-desc','').endswith(' 재생') for x in r.iter('node')), 'Playable recording entry missing'
assert any(s=='공유' for s in texts), 'File share button missing'
assert any(s=='삭제' for s in texts), 'File delete button missing'
print('QA7_OWNED_RECORDING_VISIBLE_PASS')
PY
if grep -A 22 'FATAL EXCEPTION' qa7-full-logcat.txt | grep -q "$PKG"; then
   echo "QA7_APP_CRASH_FOUND";exit 50
fi
echo "QA7_LIBRARY_REAL_FILE_END_TO_END_PASS"
