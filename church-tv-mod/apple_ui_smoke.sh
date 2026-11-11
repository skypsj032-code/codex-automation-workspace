#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK=apple-apk/church_tv_mod_pip_background_recording.apk
adb root || true
adb wait-for-device
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true

dump(){
  adb shell uiautomator dump /sdcard/apple-ui.xml >/dev/null
  adb exec-out cat /sdcard/apple-ui.xml > "apple-$1.xml"
  adb exec-out screencap -p > "apple-$1.png"
}
screen(){
  adb shell am start -n "$PKG/com.church.recordmod.$1"
  sleep 7
  dump "$2"
}
screen MobileHomeActivity home
grep -q '로고스박스' apple-home.xml
for label in 홈 라이브 보관함 더보기;do
  grep -q "$label" apple-home.xml
done
echo 'APPLE_HOME_BOTTOM_TABS_PASS'

# Test that the bottom library control is an actual navigation control.
python3 - <<'PY' > apple-library-position.txt
import xml.etree.ElementTree as ET,re
root=ET.parse('apple-home.xml').getroot()
for node in root.iter('node'):
    if node.get('content-desc')=='보관함':
        b=list(map(int,re.findall(r'\d+',node.get('bounds',''))))
        if len(b)==4:print((b[0]+b[2])//2,(b[1]+b[3])//2);break
PY
test "$(wc -w < apple-library-position.txt)" -eq 2
adb shell input tap $(cat apple-library-position.txt)
sleep 5
dump library
grep -q '녹화 보관함' apple-library.xml
grep -q '영상' apple-library.xml
grep -q '음성' apple-library.xml
echo 'APPLE_RECORDING_LIBRARY_PASS'

screen SettingsActivity settings
grep -q '설정' apple-settings.xml
grep -q '앱 아이콘' apple-settings.xml
grep -q '화면' apple-settings.xml
echo 'APPLE_GROUPED_SETTINGS_PASS'

screen RecordingScheduleActivity schedule
grep -q '자동 예약 녹화' apple-schedule.xml
echo 'APPLE_SCHEDULE_PASS'

screen WidgetDurationActivity duration
grep -q '실제 녹화 길이' apple-duration.xml
echo 'APPLE_WIDGET_DURATION_PASS'

screen MobilePlayerActivity player
grep -q '영상 녹화' apple-player.xml
echo 'APPLE_PLAYER_CONTROLS_PASS'

adb logcat -d -v threadtime > apple-ui-logcat.txt
if grep -A 25 'FATAL EXCEPTION' apple-ui-logcat.txt | grep -q "$PKG";then
  echo 'APPLE_APP_CRASH_FOUND';exit 3
fi
echo 'APPLE_LIGHT_UI_SMOKE_PASS'
