#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK=qa-apk/church_tv_mod_pip_background_recording.apk
adb root || true
adb wait-for-device
adb shell settings put secure immersive_mode_confirmations confirmed || true
adb install -r "$APK"
mkdir -p qa16
trap 'adb logcat -d -v threadtime > qa16/logcat.txt 2>/dev/null || true; adb exec-out screencap -p > qa16/final-screen.png 2>/dev/null || true' EXIT
adb logcat -c || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
mkdir -p qa8-apk
cp "$APK" qa8-apk/
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab home
sleep 8
set +e
bash church-tv-mod/qa8_audio_record_playback.sh > qa16/record.log 2>&1
prep_status=$?
set -e
if [ ! -s qa8-content-uri.txt ];then
  tail -40 qa16/record.log
  echo "WAVE_SHORT_SOURCE_FAILED: $prep_status"
  exit 31
fi
URI=$(cat qa8-content-uri.txt)
test -n "$URI"
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab more
sleep 5
adb shell am start -n "$PKG/com.church.recordmod.AudioEditorActivity" \
  --es audio_editor_uri "$URI" --es audio_editor_name qa16-source.m4a
capture(){
  adb shell uiautomator dump /sdcard/qa16.xml >/dev/null 2>&1
  adb exec-out cat /sdcard/qa16.xml > qa16/ui.xml
}
tap_text(){
  local wanted="$1" coords attempt
  for attempt in $(seq 1 10);do
    capture || true
    coords=$(python3 - "$wanted" <<'PY2'
import re,sys,xml.etree.ElementTree as ET
try: nodes=list(ET.parse('qa16/ui.xml').iter('node'))
except Exception: sys.exit(0)
if any('Viewing full screen' in n.attrib.get('text','') for n in nodes):
    targets=['Got it']
else: targets=[sys.argv[1]]
for needle in targets:
 for exact in (True,False):
  for node in nodes:
   text=node.attrib.get('text','')
   if (text==needle if exact else needle in text):
    b=[int(v) for v in re.findall(r'\d+',node.attrib.get('bounds',''))]
    if len(b)==4 and b[2]>b[0] and b[3]>b[1]:
     print(('DISMISS' if needle=='Got it' else 'TARGET'),(b[0]+b[2])//2,(b[1]+b[3])//2)
     sys.exit(0)
PY2
    )
    if [[ "$coords" == DISMISS* ]];then
      adb shell input tap ${coords#DISMISS }; sleep 2; continue
    elif [[ "$coords" == TARGET* ]];then
      adb shell input tap ${coords#TARGET }; sleep 2; return
    fi
    sleep 2
  done
  echo "QA16_MISSING_UI: $wanted";exit 81
}
for n in $(seq 1 40);do
  capture || true
  grep -q '파형 분석 완료' qa16/ui.xml && break
  if grep -q '파형 분석 실패' qa16/ui.xml;then echo QA16_PROBE_FAILED;exit 90;fi
  sleep 2
done
grep -q '파형 분석 완료' qa16/ui.xml || { echo QA16_AUDIO_ANALYSIS_FAILED;exit 82; }
# Explicitly relaunch the legacy Intro while the editor is in use. It must not
# open a fresh Home now or from its old delayed callback.
adb shell am start -n "$PKG/yonsei_church.yonsei.tv.view.Intro.IntroActivity"
sleep 8
capture
grep -q '음악 파형 편집' qa16/ui.xml || { echo QA16_INTRO_OVERLAID_EDITOR;exit 91; }
echo QA16_INTRO_REENTRY_GUARD_PASS
tap_text '원본 파일 NotebookLM으로 보내기'
capture
grep -q '원본 전체를 보낼까요' qa16/ui.xml || { echo QA16_NO_ORIGINAL_CONFIRMATION;exit 83; }
tap_text '취소'
tap_text '시작 00:00:00.000'
adb shell input text '00:00:01.000'
tap_text '적용'
tap_text '선택 구간 저장 후 NotebookLM으로 보내기'
capture
grep -q '선택 구간을 먼저 저장해 주세요' qa16/ui.xml || { echo QA16_SELECTION_GUARD_FAILED;exit 84; }
tap_text '취소'
tap_text '선택 구간 저장'
for n in $(seq 1 40);do
  capture || true
  grep -q '저장 완료' qa16/ui.xml && break
  sleep 2
done
grep -q '저장 완료' qa16/ui.xml || { echo QA16_CLIP_SAVE_FAILED;exit 85; }
grep -q '편집본 NotebookLM으로 보내기' qa16/ui.xml || { echo QA16_SAVED_CLIP_NOT_READY;exit 86; }
tap_text '시작 00:00:01.000'
adb shell input text '00:00:02.000'
tap_text '적용'
capture
grep -q '선택 구간 저장 후 NotebookLM으로 보내기' qa16/ui.xml || { echo QA16_STALE_CLIP_READY;exit 87; }
tap_text '선택 구간 저장 후 NotebookLM으로 보내기'
capture
grep -q '선택 구간을 먼저 저장해 주세요' qa16/ui.xml || { echo QA16_STALE_CLIP_NOT_GUARDED;exit 88; }
adb shell am start -n "$PKG/com.church.recordmod.RecordingLibraryActivity"
sleep 3
capture
grep -q 'qa16-source_편집_' qa16/ui.xml || { echo QA16_EDITED_AUDIO_NOT_IN_LIBRARY;exit 89; }
echo QA16_EDIT_AND_SHARE_GUARDS_PASS
