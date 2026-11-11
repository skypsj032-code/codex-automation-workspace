#!/usr/bin/env bash
set -euo pipefail
PKG="yonsei_church.yonsei.tv.mod"
APK="qa5-apk/church_tv_mod_pip_background_recording.apk"
adb root || true
adb wait-for-device
adb install -r "$APK" || exit 71
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true
# Start the native schedule Activity directly. Avoid delayed TV splash
# navigation and suppress emulator-only Quickstep-not-responding overlays.
adb shell am force-stop "$PKG" || true
adb shell am start -n "$PKG/com.church.recordmod.RecordingScheduleActivity"
sleep 5
for attempt in 1 2 3; do
  adb shell uiautomator dump /sdcard/qa5-scheduler.xml >/dev/null || true
  adb exec-out cat /sdcard/qa5-scheduler.xml > qa5-scheduler.xml || true
  if grep -q 'Quickstep isn.t responding' qa5-scheduler.xml; then
    echo 'Dismissing emulator Launcher ANR, not app error'
    python3 - <<'PY' > qa5-close-popup.txt
import xml.etree.ElementTree as ET,re
try:
 root=ET.parse('qa5-scheduler.xml').getroot()
 for n in root.iter('node'):
  if n.get('text')=='Close app':
   coords=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
   if len(coords)==4:print((coords[0]+coords[2])//2,(coords[1]+coords[3])//2)
except Exception:pass
PY
    if [ "$(wc -w < qa5-close-popup.txt)" = "2" ]; then
      adb shell input tap $(cat qa5-close-popup.txt)
    else adb shell input keyevent 4; fi
    sleep 4
    adb shell am start -n "$PKG/com.church.recordmod.RecordingScheduleActivity" || true
    sleep 3
    continue
  fi
  if grep -q '새 녹화 예약' qa5-scheduler.xml;then break;fi
  adb shell am start -n "$PKG/com.church.recordmod.RecordingScheduleActivity" || true
  sleep 4
done
grep -q '새 녹화 예약' qa5-scheduler.xml
adb exec-out screencap -p > qa5-scheduler-screen.png
grep -o '자동 예약 녹화\|새 녹화 예약\|반복\|1분 뒤' qa5-scheduler.xml | sort -u || true

# Check that the actual widget provider, scheduler and boot receiver are present.
adb shell dumpsys package "$PKG" > qa5-package.txt || true
adb shell dumpsys appwidget > qa5-widgets.txt || true
grep -E 'ChurchQuickWidget|RecordingAlarmReceiver|RecordingScheduleActivity' qa5-package.txt | head -20 || true
grep -E 'ChurchQuickWidget|church_widget' qa5-widgets.txt | head -12 || true
adb shell am broadcast -n "$PKG/com.church.recordmod.ChurchQuickWidget" \
 -a com.church.recordmod.WIDGET_REFRESH > qa5-widget-broadcast.txt || true
cat qa5-widget-broadcast.txt

python3 - <<'PY' > qa5-tap.txt
import re,xml.etree.ElementTree as ET
try:
 root=ET.parse('qa5-scheduler.xml').getroot()
 for n in root.iter('node'):
  txt=n.get('text','')
  if '1분 뒤 5분 테스트 예약' in txt:
   box=list(map(int,re.findall(r'\d+',n.get('bounds',''))))
   if len(box)==4:
    print((box[0]+box[2])//2,(box[1]+box[3])//2)
    break
except Exception as e:
 print('UNAVAILABLE',e)
PY
if [ "$(wc -w < qa5-tap.txt)" = 2 ];then
    echo 'ADD_1MINUTE_SCHEDULE'
    adb shell input tap $(cat qa5-tap.txt)
    sleep 3
else
    echo 'WARN: Quick schedule button outside visible UI'
fi
adb shell dumpsys alarm > qa5-alarm-registered.txt
grep -i -C 2 -E 'recording-schedule|com.church.recordmod.SCHEDULE_START' qa5-alarm-registered.txt | head -30 || true
adb exec-out screencap -p > qa5-schedule-created.png
adb shell input keyevent 26
sleep 75
adb shell dumpsys activity services > qa5-services-after-alarm.txt || true
adb shell dumpsys notification --noredact > qa5-notifications-after-alarm.txt || true
adb logcat -d -v threadtime > qa5-logcat.txt || true
adb shell input keyevent 26
echo 'TEST_SCHEDULED_RECORDING_SERVICE'
grep -E 'RecordingService' qa5-services-after-alarm.txt | head -10 || true
grep -E '라이브 방송 시작 확인|라이브 시작 대기|영상 녹화|녹화 종료|RecordingService' qa5-notifications-after-alarm.txt | head -14 || true
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" \
 -a com.church.recordmod.REC_STOP > /dev/null || true

python3 - <<'PY'
from pathlib import Path
txt=Path('qa5-package.txt').read_text(errors='replace')
alarm=Path('qa5-alarm-registered.txt').read_text(errors='replace')
screen=Path('qa5-scheduler.xml').read_text(errors='replace')
logs=Path('qa5-logcat.txt').read_text(errors='replace')
service=Path('qa5-services-after-alarm.txt').read_text(errors='replace')
result={
  'widget_registered':'ChurchQuickWidget' in txt,
  'alarm_receiver_registered':'RecordingAlarmReceiver' in txt,
  'scheduler_screen':'새 녹화 예약' in screen,
  'alarm_registered':'com.church.recordmod.SCHEDULE_START' in alarm,
  'recording_service_after_alarm':'RecordingService' in service,
  'app_crash':'FATAL EXCEPTION' in logs and 'ChurchMod' in logs
}
print('QA5_SCHEDULE_WIDGET_RESULTS',result)
assert result['widget_registered'] and result['alarm_receiver_registered'],result
assert result['scheduler_screen'],result
assert result['alarm_registered'],result
assert result['recording_service_after_alarm'],result
assert not result['app_crash'],result
print('QA5_WIDGET_AND_SCHEDULE_REGISTRATION_PASS')
PY

echo 'TEST_WIDGET_QUICK_AUDIO_ACTION'
adb shell am broadcast -n "$PKG/com.church.recordmod.ChurchQuickWidget" \
 -a com.church.recordmod.WIDGET_AUDIO > qa5-widget-audio-action.txt || true
sleep 6
adb shell dumpsys notification --noredact > qa5-notifications-after-widget.txt || true
adb logcat -d -v threadtime > qa5-widget-logcat.txt || true
grep -E '음성 녹음|라이브|녹화' qa5-notifications-after-widget.txt | head -16 || true
adb shell am startservice -n "$PKG/com.church.recordmod.RecordingService" \
 -a com.church.recordmod.REC_STOP >/dev/null || true
echo 'QA5_QUICK_WIDGET_BUTTON_DISPATCH_COMPLETE'
