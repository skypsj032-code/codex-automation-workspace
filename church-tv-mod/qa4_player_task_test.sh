#!/usr/bin/env bash
set -euo pipefail
PKG="yonsei_church.yonsei.tv.mod"
URL="https://ybsvod.vcast.im/vod/se20261025-sun5.mp4/index.m3u8"
adb root || true
adb wait-for-device
adb install -r player-apk/church_tv_mod_pip_background_recording.apk
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity"
sleep 4
adb shell am start -f 0x10000000 -n "$PKG/com.church.recordmod.MobilePlayerActivity" --es bannerUrl "$URL"
sleep 12
adb shell dumpsys activity activities > qa4-player-tasks.txt
adb exec-out screencap -p > qa4-playing.png
adb shell uiautomator dump /sdcard/qa4-player.xml >/dev/null || true
adb shell cat /sdcard/qa4-player.xml > qa4-player.xml || true
echo 'TEST BACK INTO APP HOME'
adb shell input keyevent 4
sleep 5
adb shell dumpsys activity activities > qa4-back-tasks.txt
adb exec-out screencap -p > qa4-pip-home.png
echo 'TEST OTHER APP'
adb shell am start -a android.settings.SETTINGS
sleep 4
adb shell dumpsys activity activities > qa4-other-tasks.txt
adb exec-out screencap -p > qa4-pip-other-app.png
echo 'TEST SETTINGS APP INTERNAL'
adb shell am start -f 0x10000000 -n "$PKG/com.church.recordmod.SettingsActivity"
sleep 4
adb shell dumpsys activity activities > qa4-settings-tasks.txt
adb exec-out screencap -p > qa4-pip-settings.png
echo 'TEST LOCK SCREEN'
adb shell input keyevent 26
sleep 6
adb shell dumpsys activity services > qa4-services-lockscreen.txt
adb shell input keyevent 26
sleep 2
adb logcat -d -v brief > qa4-playback-logcat.txt
python3 - <<'PY'
import re
from pathlib import Path
for step in ['back','other','settings']:
    t=Path('qa4-'+step+'-tasks.txt').read_text(errors='replace')
    top=t.split('  * Task{')
    pin=[p for p in top if 'mode=pinned' in p.splitlines()[0]]
    print('STEP',step,'pinned_segments',len(pin))
    if not pin:raise AssertionError('No picture in picture after '+step)
    # The one pinned task must contain the PLAYER and must NOT contain the
    # mobile home or settings screen. Previous bad build pinned two activities.
    p=pin[0]
    body=p.split('  * Task{')[0]
    print(' PINNED',p.splitlines()[0], 'PLAYER_PRESENT', 'MobilePlayerActivity' in body,
          'HOME_LEAKED', 'MobileHomeActivity' in body,
          'SETTINGS_LEAKED','SettingsActivity' in body)
    assert 'MobilePlayerActivity' in body, f'Video not inside pinned task at {step}'
    assert 'MobileHomeActivity' not in body, f'Main menu incorrectly pinned at {step}'
    assert 'SettingsActivity' not in body, f'Settings incorrectly pinned at {step}'
    print('PASS_PINNED_VIDEO_TASK',step)
log=Path('qa4-playback-logcat.txt').read_text(errors='replace')
started=log.count('SESSION_START one foreground media player')
pauses=log.count('USER_PAUSE pressed')
stops=log.count('USER_STOP pressed')
print('SESSION_STARTS',started,'PAUSES',pauses,'STOPS',stops)
assert started==1, 'Video restarted during PiP'
assert pauses==0 and stops==0, 'Video session paused/stopped without button'
svc=Path('qa4-services-lockscreen.txt').read_text(errors='replace')
assert 'PlaybackSessionService' in svc, 'Playback session service missing on screen-off'
print('QA4_PIP_TASK_CONTENT_AND_CONTINUITY_PASS')
PY
