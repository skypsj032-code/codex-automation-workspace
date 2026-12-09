#!/usr/bin/env bash
# Requires church-tv-mod/hls/sample.ts (MPEG-TS). See church-tv-mod/hls/README.md.
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
PKG=yonsei_church.yonsei.tv.mod
APK=qa-apk/church_tv_mod_pip_background_recording.apk
HOST_URL=http://127.0.0.1:8765/live.m3u8
STREAM_URL=http://10.0.2.2:8765/live.m3u8
mkdir -p qa-pip-notification
SERVER_PID=''
ACTION_DEX=''
finish(){
  adb exec-out screencap -p > qa-pip-notification/final.png 2>/dev/null || true
  adb logcat -d -v threadtime > qa-pip-notification/logcat.txt 2>/dev/null || true
  adb shell dumpsys notification --noredact > qa-pip-notification/notifications.txt 2>/dev/null || true
  if [ -n "$ACTION_DEX" ]; then adb shell rm -f "$ACTION_DEX" >/dev/null 2>&1 || true; fi
  if [ -n "$SERVER_PID" ]; then kill "$SERVER_PID" 2>/dev/null || true; fi
}
trap finish EXIT
adb root || true
adb wait-for-device
if [ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" != 1 ]; then
  echo 'Refusing to clear app data outside an emulator' >&2;exit 2
fi
adb install -r "$APK"
adb shell pm clear "$PKG" >/dev/null
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell dumpsys deviceidle whitelist +"$PKG" >/dev/null 2>&1 || true

# ponytail: Stock UI dumps work on quiet devices. Use the SDK snapshot helper
# for the live notification on emulators where progress prevents idle.
if [ -d "${ANDROID_HOME:-}/platforms" ] && command -v javac >/dev/null 2>&1; then
  android_jar=$(find "$ANDROID_HOME/platforms" -name android.jar | sort -V | tail -n 1)
  d8=$(find "$ANDROID_HOME/build-tools" -name d8 | sort -V | tail -n 1)
  if [ -f "$android_jar" ] && [ -x "$d8" ] &&
      javac -source 8 -target 8 -encoding UTF-8 -cp "$android_jar" -d qa-pip-notification \
        "$root/tests/QaNotificationAction.java" &&
      "$d8" --min-api 21 --output qa-pip-notification/actions.zip qa-pip-notification/QaNotificationAction.class; then
    ACTION_DEX="/data/local/tmp/logosbox-qa-actions-$$.zip"
    adb push qa-pip-notification/actions.zip "$ACTION_DEX" >/dev/null || ACTION_DEX=''
  fi
fi
python3 church-tv-mod/qa6_continuous_stream.py --sample hls/sample.ts --port 8765 > qa-pip-notification/server.log 2>&1 &
SERVER_PID=$!
for n in $(seq 1 30);do curl -fsS --max-time 2 "$HOST_URL" >/dev/null && break;sleep 1;done
curl -fsS --max-time 2 "$HOST_URL" >/dev/null
if adb reverse tcp:8765 tcp:8765 >/dev/null 2>&1; then
  # ponytail: Use the ADB tunnel to avoid truncated HLS bodies on the emulator host route.
  STREAM_URL="$HOST_URL"
fi
adb logcat -c

wait_log(){
  local term="$1"
  for n in $(seq 1 40);do
    adb logcat -d -v brief > qa-pip-notification/current-log.txt
    if grep -Fq "$term" qa-pip-notification/current-log.txt;then return;fi
    sleep 1
  done
  echo "LOG_MESSAGE_MISSING: $term";exit 31
}
capture_ui(){
  adb shell rm -f /sdcard/qa-pip-notification.xml || return
  adb shell uiautomator dump /sdcard/qa-pip-notification.xml >/dev/null || return
  adb exec-out cat /sdcard/qa-pip-notification.xml > qa-pip-notification/ui.xml
}
find_xy(){
  python3 - "$1" <<'PY'
import re,sys,xml.etree.ElementTree as ET
try: root=ET.parse('qa-pip-notification/ui.xml').getroot()
except Exception: sys.exit(0)
for node in root.iter('node'):
    if sys.argv[1] in (node.get('text',''),node.get('content-desc','')):
        b=[int(x) for x in re.findall(r'\d+',node.get('bounds',''))]
        if len(b)==4 and b[2]>b[0] and b[3]>b[1] and node.get('enabled')=='true':
            print((b[0]+b[2])//2,(b[1]+b[3])//2);break
PY
}
tap_notification(){
  local label="$1" coords=''
  adb shell cmd statusbar expand-notifications
  sleep 2
  for n in $(seq 1 15);do
    if [ -n "$ACTION_DEX" ]; then
      coords=$(adb shell "CLASSPATH=$ACTION_DEX:/system/framework/uiautomator.jar app_process /system/bin QaNotificationAction '$label'" | tr -d '\r') || coords=''
    fi
    [[ "$coords" =~ ^[0-9]+[[:blank:]][0-9]+$ ]] && break
    coords=''
    if capture_ui; then
      coords=$(find_xy "$label")
      [ -n "$coords" ] && break
    fi
    sleep 1
  done
  if [ -z "$coords" ];then echo "NOTIFICATION_ACTION_MISSING: $label";exit 32;fi
  adb shell input tap $coords
  adb shell cmd statusbar collapse
}
start_player(){
  adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab home >/dev/null
  sleep 3
  adb shell am start -n "$PKG/com.church.recordmod.MobilePlayerActivity" --es liveUrl "$STREAM_URL" >/dev/null
  wait_log 'SESSION_READY player prepared'
  sleep 3
}
recording_files(){
  adb shell "find /sdcard/$1 -type f $2" 2>/dev/null | tr -d '\r' | LC_ALL=C sort || true
}
wait_file(){
  local dir="$1" pattern="$2" out="$3"
  for n in $(seq 1 60);do
    recording_files "$dir" "$pattern" | LC_ALL=C comm -13 "$out.before" - > "$out"
    if [ -s "$out" ] && [[ "$(adb shell dumpsys activity services "$PKG")" != *RecordingService* ]];then return;fi
    sleep 2
  done
  echo "RECORDING_DID_NOT_SAVE: $dir";exit 33
}
api=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
if [ "$api" -lt 29 ];then
  audio_dir="Android/data/$PKG/files/Movies"
  video_dir="$audio_dir"
else
  audio_dir=Music
  video_dir=Movies
fi
audio_pattern='\( -name "*.m4a" -o -name "*.aac" \)'
video_pattern='\( -name "*.mp4" -o -name "*.m2ts" \)'
recording_files "$audio_dir" "$audio_pattern" > qa-pip-notification/audio-files.txt.before
recording_files "$video_dir" "$video_pattern" > qa-pip-notification/video-files.txt.before
start_player
tap_notification '음성 녹음'
wait_log 'NOTIFICATION_RECORD audio=true decision=START_AUDIO'
sleep 14
tap_notification '녹음 중지'
wait_log 'NOTIFICATION_RECORD audio=true decision=STOP'
wait_file "$audio_dir" "$audio_pattern" qa-pip-notification/audio-files.txt
audio=$(head -n1 qa-pip-notification/audio-files.txt | tr -d '\r')
adb pull "$audio" qa-pip-notification/audio.bin >/dev/null
ffprobe -v error -show_entries stream=codec_type -show_entries format=duration -of json qa-pip-notification/audio.bin > qa-pip-notification/audio-probe.json
python3 - <<'PY'
import json
with open('qa-pip-notification/audio-probe.json') as f: media=json.load(f)
assert any(s.get('codec_type')=='audio' for s in media.get('streams',[]))
assert float(media.get('format',{}).get('duration',0))>0.5
PY
echo NOTIFICATION_AUDIO_CAPTURE_PASS

tap_notification '영상 녹화'
wait_log 'NOTIFICATION_RECORD audio=false decision=START_VIDEO'
sleep 14
tap_notification '녹화 중지'
wait_log 'NOTIFICATION_RECORD audio=false decision=STOP'
wait_file "$video_dir" "$video_pattern" qa-pip-notification/video-files.txt
video=$(head -n1 qa-pip-notification/video-files.txt | tr -d '\r')
adb pull "$video" qa-pip-notification/video.bin >/dev/null
ffprobe -v error -show_entries stream=codec_type -show_entries format=duration -of json qa-pip-notification/video.bin > qa-pip-notification/video-probe.json
python3 - <<'PY'
import json
with open('qa-pip-notification/video-probe.json') as f: media=json.load(f)
assert any(s.get('codec_type')=='video' for s in media.get('streams',[]))
assert float(media.get('format',{}).get('duration',0))>0.5
PY
echo NOTIFICATION_VIDEO_CAPTURE_PASS

wait_pip(){
  local name="$1"
  for n in $(seq 1 30);do
    adb shell dumpsys activity activities > qa-pip-notification/pip.txt
    if grep -q 'mode=pinned' qa-pip-notification/pip.txt && grep -q "$name" qa-pip-notification/pip.txt;then return;fi
    sleep 1
  done
  echo "PIP_NOT_OPEN: $name";exit 34
}
listen_and_check(){
  adb shell am startservice -n "$PKG/com.church.recordmod.PlaybackSessionService" -a com.church.recordmod.PIP_LISTEN >/dev/null
  wait_log 'PIP_LISTEN preserving playback'
  sleep 5
  adb logcat -d -v brief > qa-pip-notification/current-log.txt
  adb shell dumpsys activity activities > qa-pip-notification/after-listen.txt
  adb shell dumpsys media_session > qa-pip-notification/media-session.txt
  if grep -q 'mode=pinned' qa-pip-notification/after-listen.txt;then echo PIP_STILL_OPEN;exit 35;fi
  if grep -q 'USER_STOP pressed' qa-pip-notification/current-log.txt;then echo PIP_STOPPED_AUDIO;exit 36;fi
  adb shell dumpsys activity services "$PKG" > qa-pip-notification/services.txt
  grep -q PlaybackSessionService qa-pip-notification/services.txt
  grep -Eq 'state=PlaybackState \{state=(PLAYING\(3\)|3[, }])' qa-pip-notification/media-session.txt
  echo PIP_LISTEN_SESSION_CONTINUES_PASS
}

adb shell am force-stop "$PKG"
adb logcat -c
start_player
adb shell input keyevent KEYCODE_HOME
wait_pip MobilePlayerActivity
listen_and_check

adb shell am force-stop "$PKG"
adb logcat -c
start_player
adb shell input keyevent KEYCODE_BACK
sleep 4
adb shell input keyevent KEYCODE_HOME
wait_pip MobileHomeActivity
listen_and_check
