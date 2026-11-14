#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
adb shell 'content query --uri content://media/external/video/media --projection _id:_display_name:mime_type:relative_path:is_pending' > qa9-video-media.txt || true
python3 - <<'PY' > qa9-video-uri.txt
import re
from pathlib import Path
s=Path('qa9-video-media.txt').read_text(encoding='utf8',errors='replace')
for row in s.splitlines():
    if ('연세중앙교회_영상_' in row or '_영상_' in row) and 'is_pending=0' in row:
        found=re.findall(r'\b_id=(\d+)',row)
        if found: print('content://media/external/video/media/'+found[-1]);break
PY
test -s qa9-video-uri.txt
URI=$(cat qa9-video-uri.txt)
VIDEO=$(head -n1 qa7-recorded-files.txt | tr -d '\r')
case "$VIDEO" in
  *.m2ts) MIME=video/mp2t ;;
  *) MIME=video/mp4 ;;
esac
echo "QA9_OPENING_SAVED_VIDEO $URI mime=$MIME"
adb logcat -c || true
adb shell am start -n "$PKG/com.church.recordmod.RecordedMediaActivity" \
    --es recorded_media_uri "$URI" --es recorded_media_mime "$MIME" \
    --es recorded_media_name "qa9_recorded_video.mp4"
sleep 9
adb shell uiautomator dump /sdcard/qa9-video-player.xml >/dev/null 2>&1 || true
adb exec-out cat /sdcard/qa9-video-player.xml > qa9-video-player.xml || true
adb exec-out screencap -p > qa9-video-player.png
adb logcat -d -v threadtime > qa9-video-playback.log || true
if ! grep -Eq '저장 영상 재생 중|영상 재생 중 · 원본은 그대로 있어요' qa9-video-player.xml;then
  echo QA9_VIDEO_IN_APP_PLAYBACK_FAILED
  grep -E 'MediaPlayer|VideoView|MediaCodec|RecordPlayer|SavedPlayback|FATAL EXCEPTION' qa9-video-playback.log | tail -85 || true
  exit 1
fi
echo QA9_VIDEO_IN_APP_PLAYBACK_PASS
