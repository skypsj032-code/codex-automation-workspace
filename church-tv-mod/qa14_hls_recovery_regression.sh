#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK=qa-apk/church_tv_mod_pip_background_recording.apk
rm -f qa14-offline
adb root || true
adb wait-for-device
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb reverse tcp:8765 tcp:8765
python3 church-tv-mod/qa14_fault_stream.py > qa14-server.log 2>&1 &
server=$!
trap 'rm -f qa14-offline; kill "$server" 2>/dev/null || true' EXIT
for n in $(seq 1 30);do
  curl -fsS http://127.0.0.1:8765/live.m3u8 >/dev/null 2>&1 && break
  sleep 1
done
adb logcat -c || true
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
  -a com.church.recordmod.REC_START --es record_url http://127.0.0.1:8765/live.m3u8 \
  --es record_mode video --ei widget_duration_minutes 0
sleep 12
touch qa14-offline
sleep 7
rm -f qa14-offline
for n in $(seq 1 35);do
  adb logcat -d -v brief > qa14-logcat.txt
  grep -q 'REC_HLS_RESUMED' qa14-logcat.txt && break
  sleep 1
done
grep -q 'REC_HLS_RETRY' qa14-logcat.txt || { echo QA14_NO_RETRY;exit 71; }
grep -q 'REC_HLS_RESUMED' qa14-logcat.txt || { echo QA14_NOT_RESUMED;exit 72; }
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" -a com.church.recordmod.REC_STOP || true
for n in $(seq 1 50);do
  if ! adb shell dumpsys activity services | grep -q 'RecordingService';then break;fi
  sleep 2
done
adb shell dumpsys notification --noredact > qa14-notification.txt
grep -q '누락\|일부' qa14-notification.txt || { echo QA14_NO_INTERRUPTION_WARNING;exit 73; }
echo QA14_RETRY_RESUME_AND_WARNING_PASS

# A permanent outage must stop after bounded retries and disclose partial data.
adb logcat -c || true
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
  -a com.church.recordmod.REC_START --es record_url http://127.0.0.1:8765/live.m3u8 \
  --es record_mode video --ei widget_duration_minutes 0
sleep 12
touch qa14-offline
for n in $(seq 1 70);do
  if ! adb shell dumpsys activity services | grep -q 'RecordingService';then break;fi
  sleep 2
done
adb shell dumpsys notification --noredact > qa14-permanent-notification.txt
grep -q '녹화가 중단되어 일부만 저장됨' qa14-permanent-notification.txt || {
  echo QA14_NO_PERMANENT_INTERRUPTION_WARNING;exit 74;
}
echo QA14_PERMANENT_OUTAGE_PARTIAL_WARNING_PASS
