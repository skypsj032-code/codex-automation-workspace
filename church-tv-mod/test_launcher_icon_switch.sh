#!/usr/bin/env bash
set -euo pipefail
PKG='yonsei_church.yonsei.tv.mod'
APK='testapk/church_tv_mod_pip_background_recording.apk'
adb root || true
adb wait-for-device
adb install -r "$APK"
# Start the settings component directly and inspect the screen before any
# assertions so a test failure cannot hide the actual Android UI state.
adb shell am force-stop "$PKG" || true
adb shell am start -n "$PKG/com.church.recordmod.SettingsActivity"
sleep 8
adb shell dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity' | tail -4 || true
adb shell uiautomator dump /sdcard/icon-settings.xml >/dev/null || true
adb exec-out cat /sdcard/icon-settings.xml > icon-settings.xml || true
adb exec-out screencap -p > icon-settings.png
adb logcat -d -v threadtime > icon-initial-logcat.txt
python3 - <<'PY'
from pathlib import Path
from xml.etree import ElementTree as ET
p=Path('icon-settings.xml')
print('INITIAL_ICON_UI_XML_BYTES',p.stat().st_size)
try:
 root=ET.parse(p).getroot()
 texts=[v.attrib.get('text','') for v in root.iter('node')]
 print('INITIAL_ICON_UI_TEXTS',texts[:60])
except Exception as ex:
 print('ICON_UI_XML_ERROR',repr(ex))
PY
grep -q '녹화 표시' icon-settings.xml; then break; fi
  echo "Settings was not ready; trying again" >&2
done
adb exec-out screencap -p > icon-settings.png
grep -q '녹화 표시' icon-settings.xml
grep -q '원본 스타일' icon-settings.xml
echo "PASS_ICON_PREVIEW_LABELS"

locate(){
  python3 - "$1" <<'PY'
import sys,xml.etree.ElementTree as ET,re
target=sys.argv[1]
root=ET.parse('icon-settings.xml').getroot()
def visit(node,parent=None):
 if node.attrib.get('text','').strip()==target:
  # Tap the labelled text directly: some launcher image previews
  # intercept touches on their image area.
  b=node.attrib.get('bounds','')
  vals=list(map(int,re.findall(r'\d+',b)))
  if len(vals)==4:
   print((vals[0]+vals[2])//2,(vals[1]+vals[3])//2)
   return True
 for c in node:
  if visit(c,node):return True
 return False
if not visit(root):sys.exit(2)
PY
}
dump_package(){
  adb shell cmd package query-activities --brief --user 0 \
    -a android.intent.action.MAIN \
    -c android.intent.category.LAUNCHER \
    -p "$PKG" > "$1" || true
  adb shell dumpsys package "$PKG" > "$2" || true
}
dump_package icon-alias-before.txt icon-pkg-before.txt
xy=$(locate '원본 스타일')
echo "Tap original icon at [$xy]"
adb shell input tap $xy
sleep 4
adb shell uiautomator dump /sdcard/icon-settings.xml >/dev/null
adb exec-out cat /sdcard/icon-settings.xml > icon-settings-after-original.xml
adb exec-out screencap -p > icon-original-selected.png
dump_package icon-alias-original.txt icon-pkg-original.txt
grep -q 'IconOriginal' icon-alias-original.txt
if grep -q 'IconRecord' icon-alias-original.txt; then echo 'FAIL: recorder alias still active'; exit 7; fi
adb shell am start -n "$PKG/com.church.recordmod.SettingsActivity"
sleep 2
adb shell uiautomator dump /sdcard/icon-settings.xml >/dev/null
adb exec-out cat /sdcard/icon-settings.xml > icon-settings.xml
xy=$(locate '● 녹화 표시 (기본)')
echo "Tap new record icon at [$xy]"
adb shell input tap $xy
sleep 4
adb shell uiautomator dump /sdcard/icon-settings.xml >/dev/null
adb exec-out cat /sdcard/icon-settings.xml > icon-settings-after-record.xml
adb exec-out screencap -p > icon-record-selected.png
dump_package icon-alias-record.txt icon-pkg-record.txt
grep -q 'IconRecord' icon-alias-record.txt
if grep -q 'IconOriginal' icon-alias-record.txt; then echo 'FAIL: original alias still active'; exit 8; fi
adb logcat -d -v threadtime > icon-logcat.txt
grep 'ICON_UI_CLICK\|ICON_CHANGE_OK' icon-logcat.txt | tail -25 || true
grep -q 'ICON_CHANGE_OK original saved=true' icon-logcat.txt
grep -q 'ICON_CHANGE_OK record saved=true' icon-logcat.txt

python3 - <<'PY'
from pathlib import Path
before=Path('icon-pkg-before.txt').read_text(errors='replace')
old=Path('icon-pkg-original.txt').read_text(errors='replace')
rec=Path('icon-pkg-record.txt').read_text(errors='replace')
for label,s in [('before',before),('original',old),('rec',rec)]:
 print('LAUNCHER_STATE',label,'has_original','com.church.recordmod.IconOriginal' in s,'has_record','com.church.recordmod.IconRecord' in s)
assert 'com.church.recordmod.IconOriginal' in old and 'com.church.recordmod.IconRecord' in rec
assert '사용 중' in Path('icon-settings-after-original.xml').read_text()
assert '사용 중' in Path('icon-settings-after-record.xml').read_text()
log=Path('icon-logcat.txt').read_text(errors='replace')
assert 'AndroidRuntime: FATAL EXCEPTION' not in log
print('ICON_SELECTION_UI_AND_LAUNCHER_SMOKE_PASS')
PY
