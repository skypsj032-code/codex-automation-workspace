#!/usr/bin/env bash
set -euo pipefail
PKG='yonsei_church.yonsei.tv.mod'
APK='mobile-apk/church_tv_mod_pip_background_recording.apk'
function note(){ echo "::notice::$*"; }
adb root || true
adb wait-for-device
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity"
sleep 5
adb shell uiautomator dump /sdcard/qa2-home.xml || true
adb shell cat /sdcard/qa2-home.xml > qa2-home-ui.xml || true
grep -oE '기도음악|다시보기|검색|뉴스|문화·행사|어린이|기획·특집' qa2-home-ui.xml | sort -u || true
adb shell am start -n "$PKG/com.church.recordmod.SettingsActivity"
sleep 3
adb shell uiautomator dump /sdcard/qa2-settings.xml || true
adb shell cat /sdcard/qa2-settings.xml > qa2-settings-ui.xml || true
grep -oE '세로 화면|기본 화면 방향|MP4|PIP|라이브' qa2-settings-ui.xml | sort -u || true
adb shell am start -n "$PKG/com.church.recordmod.MobilePlayerActivity" --es bannerUrl 'http://10.0.2.2:8765/live.m3u8'
sleep 4
adb shell uiautomator dump /sdcard/qa2-player.xml || true
adb shell cat /sdcard/qa2-player.xml > qa2-player-ui.xml || true
grep -oE '녹화|음성|작은창|설정' qa2-player-ui.xml | sort -u || true

echo 'QA2 TEST 1: AUDIO M4A RECORD WITH SCREEN OFF'
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
    -a com.church.recordmod.REC_START --es record_url 'http://10.0.2.2:8765/live.m3u8' --es record_mode audio
adb shell input keyevent 26
sleep 17
adb shell dumpsys power | grep -E 'mWakefulness|Display Power' | head -6 || true
adb shell input keyevent 26
adb shell find /sdcard/Music -type f -name '*.m4a' > qa2-found-m4a.txt || true
cat qa2-found-m4a.txt
if [[ -s qa2-found-m4a.txt ]]; then
   adb pull "$(head -n1 qa2-found-m4a.txt | tr -d '\r')" qa2-test-audio.m4a
   ffprobe -v error -show_entries format=duration,size -show_entries stream=codec_name,codec_type -of json qa2-test-audio.m4a > qa2-audio-ffprobe.json || true
   cat qa2-audio-ffprobe.json
fi

echo 'QA2 TEST 2: VIDEO MP4 RECORD WITH SCREEN OFF'
adb shell am start-foreground-service -n "$PKG/com.church.recordmod.RecordingService" \
    -a com.church.recordmod.REC_START --es record_url 'http://10.0.2.2:8765/live.m3u8' --es record_mode video
adb shell input keyevent 26
sleep 17
adb shell dumpsys power | grep -E 'mWakefulness|Display Power' | head -6 || true
adb shell input keyevent 26
adb shell find /sdcard/Movies -type f \( -name '*.mp4' -o -name '*.ts' \) > qa2-found-video.txt || true
cat qa2-found-video.txt
if [[ -s qa2-found-video.txt ]]; then
   adb pull "$(head -n1 qa2-found-video.txt | tr -d '\r')" qa2-test-video.bin
   ffprobe -v error -show_entries format=duration,size,format_name -show_entries stream=codec_name,codec_type -of json qa2-test-video.bin > qa2-video-ffprobe.json || true
   cat qa2-video-ffprobe.json
fi
adb shell dumpsys notification --noredact > qa2-notifications.txt || true
adb logcat -d -v threadtime > qa2-logcat.txt
if grep -A 25 'FATAL EXCEPTION' qa2-logcat.txt | grep -q "$PKG"; then
    echo 'QA2_APP_CRASH'; exit 3
fi
python3 - <<'PY'
import json,pathlib
checks={}
for media,name in [('audio','qa2-audio-ffprobe.json'),('video','qa2-video-ffprobe.json')]:
    p=pathlib.Path(name)
    try:
        doc=json.loads(p.read_text())
        streams=doc.get('streams',[])
        checks[media]={'valid':bool(streams),
                      'codecs':[(x.get('codec_type'),x.get('codec_name')) for x in streams],
                      'duration':doc.get('format',{}).get('duration'),
                      'bytes':doc.get('format',{}).get('size')}
    except Exception as e:checks[media]={'valid':False,'error':str(e)}
pathlib.Path('qa2-result.json').write_text(json.dumps(checks,ensure_ascii=False,indent=2))
print('QA2_RECORDING_RESULT',json.dumps(checks,ensure_ascii=False))
PY
test -s qa2-found-m4a.txt
test -s qa2-found-video.txt
python3 - <<'PY'
import json
d=json.load(open('qa2-result.json'))
assert d['audio']['valid'],d['audio']
assert d['video']['valid'],d['video']
assert any(k=='audio' for k,c in d['audio']['codecs']),d
assert any(k=='video' for k,c in d['video']['codecs']),d
print('QA2_E2E_AUDIO_VIDEO_SUCCESS')
PY
