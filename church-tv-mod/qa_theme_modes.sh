#!/usr/bin/env bash
# Run only on a disposable Android emulator: this resets the app's test data.
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK=qa-apk/church_tv_mod_pip_background_recording.apk
OUT=qa-theme
mkdir -p "$OUT"
adb root >/dev/null 2>&1 || true
adb wait-for-device
if [ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" != 1 ]; then
  echo 'Refusing to clear app data outside an emulator' >&2;exit 2
fi
adb install -r "$APK" >/dev/null
adb shell pm clear "$PKG" >/dev/null
adb shell cmd uimode night no >/dev/null
adb shell am start -n "$PKG/com.church.recordmod.SettingsActivity" >/dev/null

capture_ui(){
  adb shell uiautomator dump /sdcard/qa-theme.xml >/dev/null
  adb exec-out cat /sdcard/qa-theme.xml > "$OUT/ui.xml"
}
wait_text(){
  local text="$1"
  for n in $(seq 1 30);do
    capture_ui
    if grep -Fq "$text" "$OUT/ui.xml";then return;fi
    sleep 1
  done
  echo "UI_TEXT_MISSING: $text" >&2;exit 3
}
tap_choice(){
  local label="$1" xy
  wait_text "$label 테마 선택"
  xy=$(python3 - "$label" "$OUT/ui.xml" <<'PY'
import re,sys,xml.etree.ElementTree as ET
for v in ET.parse(sys.argv[2]).iter('node'):
 if v.get('content-desc','').startswith(sys.argv[1]+' 테마 선택'):
  b=[int(x) for x in re.findall(r'\d+',v.get('bounds',''))]
  if len(b)==4 and b[2]>b[0] and b[3]>b[1]:
   print((b[0]+b[2])//2,(b[1]+b[3])//2);break
PY
  )
  test -n "$xy"
  adb shell input tap $xy
  wait_text "$label 테마 선택됨"
}
assert_canvas(){
  local name="$1" color="$2"
  for n in $(seq 1 30);do
    adb exec-out screencap -p > "$OUT/$name.png"
    if python3 - "$OUT/$name.png" "$color" <<'PY'
from PIL import Image
import sys
im=Image.open(sys.argv[1]).convert('RGB')
expected=tuple(bytes.fromhex(sys.argv[2]))
actual=im.getpixel((min(3,im.width-1),im.height//2))
sys.exit(0 if max(abs(a-b) for a,b in zip(actual,expected))<=4 else 1)
PY
    then return;fi
    sleep 1
  done
  echo "THEME_BACKGROUND_MISMATCH: $name expected=$color" >&2;exit 4
}
wait_text '자동 테마 선택됨'
assert_canvas auto-light ece9e0
adb shell cmd uimode night yes >/dev/null
wait_text '자동 테마 선택됨'
assert_canvas auto-dark 121216
tap_choice '밝게'
assert_canvas forced-light ece9e0
adb shell cmd uimode night no >/dev/null
tap_choice '어둡게'
assert_canvas forced-dark 121216
tap_choice '자동'
assert_canvas returned-auto-light ece9e0
adb shell input keyevent KEYCODE_BACK
wait_text '연세중앙교회'
assert_canvas home-light ece9e0
adb logcat -d -v threadtime > "$OUT/logcat.txt"
echo THEME_AUTOMATIC_AND_MANUAL_UI_PASS
