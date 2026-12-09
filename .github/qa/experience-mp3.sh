#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK=qa-apk/church_tv_mod_pip_background_recording.apk
mkdir -p qa17 qa8-apk
trap 'adb logcat -d -v threadtime > qa17/logcat.txt 2>/dev/null || true; adb exec-out screencap -p > qa17/final.png 2>/dev/null || true' EXIT
adb root || true
adb wait-for-device
adb shell settings put secure immersive_mode_confirmations confirmed || true
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell dumpsys deviceidle whitelist +"$PKG" >/dev/null 2>&1 || true
cp "$APK" qa8-apk/
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab home
sleep 8
set +e
bash church-tv-mod/qa8_audio_record_playback.sh > qa17/prepare.log 2>&1
prep=$?
set -e
if [ ! -s qa8-content-uri.txt ] || [ ! -s qa8-saved-files.txt ];then
 tail -40 qa17/prepare.log;echo "QA17_SOURCE_FAILURE=$prep";exit 61
fi
URI=$(cat qa8-content-uri.txt)
FILE=$(head -n1 qa8-saved-files.txt | tr -d '\r')
adb shell am force-stop "$PKG"
adb push qa17-source.mp3 "$FILE" >/dev/null
adb shell input keyevent KEYCODE_WAKEUP || true
adb shell wm dismiss-keyguard || true
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab more
sleep 4
adb shell am start -n "$PKG/com.church.recordmod.AudioEditorActivity" \
 --es audio_editor_uri "$URI" --es audio_editor_name qa17-source.mp3
capture(){
 adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
 adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
 adb shell uiautomator dump /sdcard/qa17.xml >/dev/null 2>&1 || true
 adb exec-out cat /sdcard/qa17.xml > qa17/ui.xml || true
 local coords
 coords=$(python3 .github/qa/system-ui-wait.py qa17/ui.xml)
 if [ -n "$coords" ];then
  adb shell input tap $coords;sleep 2
  adb shell uiautomator dump /sdcard/qa17.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/qa17.xml > qa17/ui.xml || true
 fi
}
tap_text(){
 local wanted="$1" coords
 for n in $(seq 1 12);do
  capture
  coords=$(python3 - "$wanted" <<'PY2'
import re,sys,xml.etree.ElementTree as E
try:nodes=list(E.parse('qa17/ui.xml').iter('node'))
except Exception:sys.exit(0)
if any('Viewing full screen' in n.get('text','') for n in nodes):targets=['Got it']
else:targets=[sys.argv[1]]
for target in targets:
 for exact in (True,False):
  for n in nodes:
   values=[n.get('text',''),n.get('content-desc','')]
   if any(v==target if exact else target in v for v in values):
    b=[int(x) for x in re.findall(r'\d+',n.get('bounds',''))]
    if len(b)==4 and b[2]>b[0] and b[3]>b[1] and n.get('enabled')=='true':
     print(('DISMISS' if target=='Got it' else 'TARGET'),(b[0]+b[2])//2,(b[1]+b[3])//2);sys.exit(0)
PY2
 )
  if [[ "$coords" == DISMISS* ]];then adb shell input tap ${coords#DISMISS };sleep 2;continue
  elif [[ "$coords" == TARGET* ]];then adb shell input tap ${coords#TARGET };sleep 2;return;fi
  sleep 2
 done
 echo "QA17_UI_MISSING: $wanted";exit 62
}
for n in $(seq 1 40);do capture;grep -q '파형 분석 완료' qa17/ui.xml && break;sleep 2;done
grep -q '파형 분석 완료' qa17/ui.xml || { echo QA17_ANALYSIS_FAILED;exit 63; }
cp qa17/ui.xml qa17/editor-initial.xml
adb exec-out screencap -p > qa17/editor-initial.png
python3 - <<'PY2'
import re,xml.etree.ElementTree as E
nodes=list(E.parse('qa17/editor-initial.xml').iter('node'))
for needle in ['▶ 재생','이전 편집으로 돌아가기','다음 편집으로 다시 실행']:
 matches=[n for n in nodes if needle in (n.get('text','')+' '+n.get('content-desc',''))]
 assert matches, 'missing persistent transport: '+needle
 b=[int(v) for v in re.findall(r'\d+',matches[0].get('bounds',''))]
 assert len(b)==4 and b[2]>b[0] and b[3]>b[1], 'transport outside screen: '+needle
print('QA17_VISIBLE_TRANSPORT_PASS')
PY2
tap_text '▶ 재생'
for n in $(seq 1 30);do capture;grep -q 'Ⅱ 일시정지' qa17/ui.xml && break;sleep 2;done
grep -q 'Ⅱ 일시정지' qa17/ui.xml || { echo QA17_PLAY_FAILED;exit 64; }
tap_text 'Ⅱ 일시정지'
capture
grep -q '▶ 이어 듣기' qa17/ui.xml || { echo QA17_PAUSE_FAILED;exit 65; }
tap_text '▶ 이어 듣기'
echo QA17_PLAY_PAUSE_RESUME_PASS
tap_text '시작 00:00:00.000'
adb shell input text '00:00:01.000'
tap_text '적용'
tap_text '이전 편집으로 돌아가기'
capture
grep -q '시작 00:00:00.000' qa17/ui.xml || { echo QA17_UNDO_FAILED;exit 66; }
tap_text '다음 편집으로 다시 실행'
capture
grep -q '시작 00:00:01.000' qa17/ui.xml || { echo QA17_REDO_FAILED;exit 67; }
echo QA17_UNDO_REDO_PASS
tap_text '선택 구간 저장'
capture
grep -q 'MP3 정보와 저장' qa17/ui.xml || { echo QA17_MP3_TAG_DIALOG_MISSING;exit 68; }
cp qa17/ui.xml qa17/tags.xml
adb exec-out screencap -p > qa17/tags.png
mapfile -t coords < <(python3 - <<'PY2'
import re,xml.etree.ElementTree as E
nodes=[n for n in E.parse('qa17/tags.xml').iter('node') if n.get('class')=='android.widget.EditText']
for n in nodes[:3]:
 b=[int(v) for v in re.findall(r'\d+',n.get('bounds',''))]
 if len(b)==4 and b[2]>b[0] and b[3]>b[1]:print((b[0]+b[2])//2,(b[1]+b[3])//2)
PY2
)
[ "${#coords[@]}" -eq 3 ] || { echo QA17_MP3_FIELDS_NOT_VISIBLE;exit 69; }
values=(QA_NEW_TITLE QA_NEW_ARTIST QA_NEW_ALBUM)
expected=(Original OriginalArtist OriginalAlbum)
adb shell input tap ${coords[0]}
for i in 0 1 2;do
 if [ "$i" -gt 0 ];then adb shell input keyevent KEYCODE_TAB;fi
 capture
 python3 - "${expected[$i]}" <<'PY2'
import sys,xml.etree.ElementTree as E
nodes=[n for n in E.parse('qa17/ui.xml').iter('node') if n.get('class')=='android.widget.EditText' and n.get('focused')=='true']
assert nodes and nodes[0].get('text')==sys.argv[1], 'wrong field focused: '+str([(n.get('text'),n.get('bounds')) for n in nodes])
PY2
 adb shell input keyevent 123
 adb shell input keyevent $(printf '67 %.0s' $(seq 1 32))
 adb shell input text "${values[$i]}"
done
adb shell input keyevent 4 || true
tap_text '저장'
for n in $(seq 1 50);do capture;grep -q '저장 완료' qa17/ui.xml && break;sleep 2;done
grep -q '저장 완료' qa17/ui.xml || { echo QA17_MP3_SAVE_FAILED;exit 70; }
adb shell 'find "/sdcard/Music/로고스박스 편집" -name "*.mp3" -type f' | tr -d '\r' > qa17/clip-path.txt
test -s qa17/clip-path.txt
adb pull "$(head -n1 qa17/clip-path.txt)" qa17/edited.mp3 >/dev/null
adb pull "$FILE" qa17/source-after.mp3 >/dev/null
cmp qa17-source.mp3 qa17/source-after.mp3
ffprobe -v error -show_entries format_tags=title,artist,album,date,genre,track -of json qa17/edited.mp3 > qa17/tags.json
ffmpeg -v error -xerror -i qa17/edited.mp3 -t 3 -ac 1 -f s16le qa17/decoded.pcm
python3 - <<'PY2'
import array,json
t=json.load(open('qa17/tags.json'))['format']['tags']
assert t.get('title')=='QA_NEW_TITLE',t
assert t.get('artist')=='QA_NEW_ARTIST',t
assert t.get('album')=='QA_NEW_ALBUM',t
assert t.get('date')=='2020' and t.get('genre')=='Speech' and t.get('track')=='1',t
pcm=array.array('h');pcm.frombytes(open('qa17/decoded.pcm','rb').read())
assert len(pcm)>20000 and max(map(abs,pcm))>200,'MP3 output is silent'
print('QA17_MP3_TAGS_AUDIO_AND_ORIGINAL_PASS',t)
PY2
