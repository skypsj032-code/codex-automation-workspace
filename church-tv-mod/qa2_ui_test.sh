#!/usr/bin/env bash
set -euo pipefail
APP='yonsei_church.yonsei.tv.mod'
adb root || true
adb wait-for-device
adb install -r mobile-apk/church_tv_mod_pip_background_recording.apk

dump(){
  adb shell uiautomator dump /sdcard/qa2-ui.xml >/dev/null
  adb shell cat /sdcard/qa2-ui.xml > qa2-current-ui.xml
}
center_for(){
  local label="$1" attr="$2"
  python3 - "$label" "$attr" <<'PY'
import sys,xml.etree.ElementTree as ET,re
name,attr=sys.argv[1:3]
try:r=ET.parse('qa2-current-ui.xml').getroot()
except:sys.exit(1)
for n in r.iter('node'):
 if n.get(attr)==name and n.get('clickable')=='true':
  b=n.get('bounds','')
  k=list(map(int,re.findall(r'\d+',b)))
  if len(k)==4 and k[0]<k[2] and k[1]<k[3] and (k[2]-k[0])>=100:
   print((k[0]+k[2])//2,(k[1]+k[3])//2)
   sys.exit(0)
sys.exit(1)
PY
}
tap_horizontal(){
  local label="$1" xy
  for _ in {1..7};do
    dump
    if xy="$(center_for "$label" 'text')"; then
      echo "TAPPING [$label] [$xy]"
      adb shell input tap $xy
      sleep 5
      return 0
    fi
    adb shell input swipe 915 370 270 370 300
    sleep 1
  done
  echo "FAIL: No horizontal menu button '$label'"
  return 1
}
adb shell am start -n "$APP/com.church.recordmod.MobileHomeActivity"
sleep 9
dump
grep -q '연세중앙교회' qa2-current-ui.xml
adb exec-out screencap -p > qa2-home.png

tap_horizontal '기도음악'
dump
adb exec-out screencap -p > qa2-prayer.png
if ! grep -q '기도음악 Ver.1' qa2-current-ui.xml;then
 echo 'FAIL: Prayer results not loaded from P000'
 exit 11
fi
echo 'PASS: Prayer P000 returns matching content'

tap_horizontal '다시보기'
dump
adb exec-out screencap -p > qa2-replay.png
python3 - <<'PY'
import xml.etree.ElementTree as ET
r=ET.parse('qa2-current-ui.xml').getroot()
txt=[n.get('text','') for n in r.iter('node')]
assert any('다시보기' in x for x in txt)
assert sum(bool(x and len(x)>15 and '영상 목록' not in x and '다시보기' not in x) for x in txt)>=3,txt
print('PASS: replay R000 screen content loaded')
PY

tap_horizontal '검색'
dump
adb exec-out screencap -p > qa2-search.png
grep -q '검색어 입력' qa2-current-ui.xml
echo 'PASS: Search tab UI has query input'
adb shell am start -n "$APP/com.church.recordmod.SettingsActivity"
sleep 5
for i in {1..5};do
 dump
 if xy="$(center_for '영상 화면 기능 버튼 표시' 'content-desc')";then
   adb shell input tap $xy
   echo 'Toggled hide-controls preference'
   break
 fi
 adb shell input swipe 530 1920 530 670 380
 sleep 1
done
sleep 2
adb shell cat "/data/data/$APP/shared_prefs/church_tv_user_options_v3.xml" > qa2-preferences.xml || true
grep 'show_controls' qa2-preferences.xml
grep -q 'name="show_controls" value="false"' qa2-preferences.xml

adb shell am start -n "$APP/com.church.recordmod.MobilePlayerActivity" --es bannerUrl 'https://ybsvod.vcast.im/vod/se20261025-sun5.mp4/index.m3u8'
sleep 6
dump
adb exec-out screencap -p > qa2-hidden-controls.png
if grep -q '영상 녹화' qa2-current-ui.xml;then
 echo 'FAIL: hide-controls preference ignored'
 exit 13
fi
echo 'PASS: hidden controls preference is stored and applied'
adb logcat -d -v threadtime > qa2-ui-logcat.txt
if grep -A 20 -E 'FATAL EXCEPTION' qa2-ui-logcat.txt | grep -q "$APP";then
 echo 'FAIL: app crash';exit 14
fi
echo 'QA2_MOBILE_MENU_AND_SETTINGS_PASS'
