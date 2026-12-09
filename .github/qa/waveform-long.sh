#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK=qa-apk/church_tv_mod_pip_background_recording.apk
mkdir -p qa8-apk wave-fixed
trap 'adb logcat -d -v threadtime > wave-fixed/final-logcat.txt 2>/dev/null || true; adb exec-out screencap -p > wave-fixed/final-screen.png 2>/dev/null || true' EXIT
cp "$APK" qa8-apk/
adb root || true
adb wait-for-device
adb shell settings put secure immersive_mode_confirmations confirmed || true
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell dumpsys deviceidle whitelist +"$PKG" >/dev/null 2>&1 || true
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab home
sleep 8
set +e
bash church-tv-mod/qa8_audio_record_playback.sh > wave-fixed/record.log 2>&1
prep_status=$?
set -e
if [ ! -s qa8-content-uri.txt ] || [ ! -s qa8-saved-files.txt ];then
  tail -40 wave-fixed/record.log
  echo "WAVE_SOURCE_PREPARATION_FAILED: $prep_status"
  exit 31
fi
URI=$(cat qa8-content-uri.txt)
FILE=$(head -n1 qa8-saved-files.txt | tr -d '\r')
test -n "$URI" && test -n "$FILE"
adb shell am force-stop "$PKG"
adb push qa-long.m4a "$FILE" > wave-fixed/push.log 2>&1
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab home
sleep 7
adb shell am start -n "$PKG/com.church.recordmod.AudioEditorActivity" --es audio_editor_uri "$URI" --es audio_editor_name qa-long.m4a
sleep 10
capture(){
  adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  adb shell uiautomator dump /sdcard/wave-fixed.xml >/dev/null 2>&1
  adb exec-out cat /sdcard/wave-fixed.xml > wave-fixed/ui.xml
  local wait_coords
  wait_coords=$(python3 .github/qa/system-ui-wait.py wave-fixed/ui.xml)
  if [ -n "$wait_coords" ];then
    adb shell input tap $wait_coords
    sleep 3
    adb shell uiautomator dump /sdcard/wave-fixed.xml >/dev/null 2>&1
    adb exec-out cat /sdcard/wave-fixed.xml > wave-fixed/ui.xml
  fi
}
tap_text(){
  local wanted="$1" coords attempt
  for attempt in $(seq 1 8);do
    capture || true
    coords=$(python3 - "$wanted" <<'PY2'
import re,sys,xml.etree.ElementTree as ET
try: nodes=list(ET.parse('wave-fixed/ui.xml').iter('node'))
except Exception: sys.exit(0)
if any('Viewing full screen' in n.attrib.get('text','') for n in nodes): targets=['Got it']
else: targets=[sys.argv[1]]
for needle in targets:
 for exact in (True,False):
  for node in nodes:
   values=[node.attrib.get('text',''),node.attrib.get('content-desc','')]
   if any((text==needle if exact else needle in text) for text in values):
    b=[int(v) for v in re.findall(r'\d+',node.attrib.get('bounds',''))]
    if len(b)==4 and b[2]>b[0] and b[3]>b[1]:
     print(('DISMISS' if needle=='Got it' else 'TARGET'),(b[0]+b[2])//2,(b[1]+b[3])//2)
     sys.exit(0)
PY2
    )
    if [[ "$coords" == DISMISS* ]];then adb shell input tap ${coords#DISMISS };sleep 2;continue
    elif [[ "$coords" == TARGET* ]];then adb shell input tap ${coords#TARGET };sleep 2;return;fi
    sleep 2
  done
  echo "WAVE_UI_ELEMENT_MISSING: $wanted";exit 51
}
for n in $(seq 1 20);do
 capture || true
 grep -q '소리 감지' wave-fixed/ui.xml && break
 sleep 2
done
cp wave-fixed/ui.xml wave-fixed/first.xml
adb exec-out screencap -p > wave-fixed/first.png
python3 - <<'PY2'
import xml.etree.ElementTree as ET
nodes=list(ET.parse('wave-fixed/first.xml').iter('node'))
for n in nodes:
 t=n.get('text','');d=n.get('content-desc','')
 if ('파형' in t or '저장' in t or '파형' in d):
  print('WAVE_UI:',repr(t),repr(d),'enabled=',n.get('enabled'))
assert any('음악 파형 편집' in n.get('text','') for n in nodes), 'editor not visible'
assert not any('파형 분석 실패' in n.get('text','') for n in nodes), 'waveform analysis failed'
assert any('파형 데이터' in n.get('content-desc','') and '소리 감지' in n.get('content-desc','') for n in nodes), 'no actual non-silent waveform snapshot was published'
buttons=[n for n in nodes if '선택 구간 저장' in n.get('text','') and 'NotebookLM' not in n.get('text','')]
assert buttons and buttons[0].get('enabled')=='true', 'editing remained blocked by waveform scan'
print('LONG_WAVEFORM_PARTIAL_AND_EDITABLE_PASS')
PY2
# Preview and save while the long-file waveform is still loading.
tap_text '▶ 재생'
for n in $(seq 1 15);do
 capture || true
 grep -q 'Ⅱ 일시정지' wave-fixed/ui.xml && break
 sleep 2
done
grep -q 'Ⅱ 일시정지' wave-fixed/ui.xml || { echo WAVE_PREVIEW_DURING_SCAN_FAILED;exit 56; }
echo LONG_WAVEFORM_PREVIEW_DURING_SCAN_PASS
tap_text 'Ⅱ 일시정지'
tap_text '끝 '
adb shell input text '00:00:10.000'
tap_text '적용'
capture
grep -q '00:00:10.000' wave-fixed/ui.xml || { echo WAVE_SELECTION_CHANGE_FAILED;exit 52; }
sleep 4
capture
grep -q '00:00:10.000' wave-fixed/ui.xml || { echo WAVE_SELECTION_RESET_DURING_SCAN;exit 55; }
echo WAVE_SELECTION_STABLE_DURING_SCAN_PASS
tap_text '선택 구간 저장'
for n in $(seq 1 60);do
 capture || true
 grep -q '저장 완료' wave-fixed/ui.xml && break
 sleep 2
done
grep -q '저장 완료' wave-fixed/ui.xml || { echo WAVE_SAVE_WHILE_SCANNING_FAILED;exit 53; }
adb shell 'find "/sdcard/Music/로고스박스 편집" -type f' | tr -d '\r' > wave-fixed/clip-path.txt
test -s wave-fixed/clip-path.txt || { echo WAVE_CLIP_NOT_FOUND;exit 54; }
adb pull "$(head -n1 wave-fixed/clip-path.txt)" wave-fixed/clip.bin >/dev/null
ffprobe -v error -show_entries stream=codec_type -show_entries format=duration -of json wave-fixed/clip.bin > wave-fixed/clip.json
python3 - <<'PY2'
import json
v=json.load(open('wave-fixed/clip.json'))
assert any(s.get('codec_type')=='audio' for s in v.get('streams',[])), 'edited file lacks audio'
d=float(v['format']['duration'])
assert 9<d<11, f'expected about ten seconds, got {d}'
print('LONG_WAVEFORM_EDIT_DURING_SCAN_PASS',d)
PY2
adb logcat -d -v threadtime > wave-fixed/logcat.txt
