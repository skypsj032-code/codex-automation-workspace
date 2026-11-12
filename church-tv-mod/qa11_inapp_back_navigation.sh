#!/usr/bin/env bash
set -euo pipefail
PKG=yonsei_church.yonsei.tv.mod
APK=qa11-apk/church_tv_mod_pip_background_recording.apk
adb root || true
adb wait-for-device
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true

focus(){
  local tag="$1" expected="$2"
  sleep 2
  adb shell dumpsys activity activities > "qa11-focus-$tag.txt" || true
  adb shell dumpsys window windows > "qa11-window-$tag.txt" || true
  adb shell uiautomator dump "/sdcard/qa11-$tag.xml" >/dev/null 2>&1 || true
  adb exec-out cat "/sdcard/qa11-$tag.xml" > "qa11-$tag.xml" || true
  adb exec-out screencap -p > "qa11-$tag.png" || true
  if ! grep -E "(topResumedActivity|mResumedActivity).*$expected" "qa11-focus-$tag.txt" >/dev/null;then
    if ! grep -E "(mCurrentFocus|mFocusedApp).*$expected" "qa11-window-$tag.txt" >/dev/null;then
      echo "QA11_WRONG_FOCUSED_SCREEN_$tag expected=$expected"
      grep -E 'topResumedActivity|mResumedActivity|mCurrentFocus|mFocusedApp' \
        "qa11-focus-$tag.txt" "qa11-window-$tag.txt" | tail -12 || true
      exit 41
    fi
  fi
  echo "QA11_FOCUS_PASS $tag $expected"
}
tap_tab(){
  local tag="$1" title="$2" xy
  adb shell uiautomator dump "/sdcard/qa11-$tag-nav.xml" >/dev/null 2>&1 || true
  adb exec-out cat "/sdcard/qa11-$tag-nav.xml" > "qa11-$tag-nav.xml"
  xy=$(python3 - "$title" "qa11-$tag-nav.xml" <<'PY'
import re,sys
from xml.etree import ElementTree as ET
for n in ET.parse(sys.argv[2]).getroot().iter("node"):
    if n.attrib.get("content-desc")==sys.argv[1]+" 탭":
        a,b,c,d=map(int,re.findall(r"\d+",n.attrib["bounds"]))
        print((a+c)//2,(b+d)//2)
        break
PY
)
  if [ -z "$xy" ];then echo "QA11_TAB_NOT_FOUND $title";exit 42;fi
  adb shell input tap $xy
}

echo QA11_ROOT_SINGLE_BACK_NOT_EXIT
adb shell am force-stop "$PKG" || true
adb shell am start -n "$PKG/com.church.recordmod.MobileHomeActivity" --es open_tab home
focus root_home MobileHomeActivity
adb shell input keyevent 4
focus home_one_back MobileHomeActivity
echo QA11_HOME_SINGLE_BACK_STAYS_IN_APP_PASS

tap_tab home_one_back 라이브
# When the official live stream is already running and auto-enter is enabled,
# selecting the Live tab legitimately opens the *internal* player immediately.
# Both paths must return to the main Home screen after one Back.
sleep 2
adb shell dumpsys activity activities > qa11-live-transition.txt
if grep -E 'topResumedActivity=.*MobilePlayerActivity' qa11-live-transition.txt >/dev/null;then
  focus live_tab MobilePlayerActivity
  echo QA11_LIVE_AUTO_PLAYER_IN_APP_PASS
else
  focus live_tab MobileHomeActivity
fi
adb shell input keyevent 4
focus live_back MobileHomeActivity
grep -q '지금 방송' qa11-live_back.xml || { echo QA11_BACK_FROM_LIVE_NOT_HOME;exit 43; }
echo QA11_LIVE_TO_HOME_BACK_PASS

tap_tab live_back 더보기
focus more_tab MobileHomeActivity
grep -q '둘러보기' qa11-more_tab.xml || { echo QA11_MORE_NOT_OPENED;exit 44; }
adb shell input keyevent 4
focus more_back MobileHomeActivity
grep -q '지금 방송' qa11-more_back.xml || { echo QA11_BACK_FROM_MORE_NOT_HOME;exit 45; }
echo QA11_MORE_TO_HOME_BACK_PASS

tap_tab more_back 보관함
focus library_tab RecordingLibraryActivity
adb shell input keyevent 4
focus library_back MobileHomeActivity
echo QA11_LIBRARY_TO_HOME_BACK_PASS

for cls in SettingsActivity AudioEditorActivity RecordingScheduleActivity WidgetDurationActivity;do
  adb shell am start -n "$PKG/com.church.recordmod.$cls"
  focus "open_$cls" "$cls"
  adb shell input keyevent 4
  focus "back_$cls" MobileHomeActivity
done
echo QA11_ALL_DETAIL_BACK_PASS

adb shell am start -n "$PKG/com.church.recordmod.MobilePlayerActivity" \
  --es bannerUrl "https://example.com/qa11-no-video.mp4"
focus stream_player MobilePlayerActivity
adb shell input keyevent 4
focus player_back MobileHomeActivity
echo QA11_STREAM_PLAYER_BACK_HOME_PASS

adb shell am start -n "$PKG/com.church.recordmod.RecordedMediaActivity" \
  --es recorded_media_uri "content://media/external/video/media/999999" \
  --es recorded_media_name "QA11_smoke.mp4" \
  --es recorded_media_mime "video/mp4"
focus saved_player RecordedMediaActivity
adb shell input keyevent 4
focus saved_back RecordingLibraryActivity
adb shell input keyevent 4
focus saved_library_back MobileHomeActivity
echo QA11_SAVED_PLAYER_TO_LIBRARY_TO_HOME_PASS

adb shell am force-stop "$PKG" || true
adb shell am start -n "$PKG/com.church.recordmod.RecordingLibraryActivity"
focus standalone_library RecordingLibraryActivity
adb shell input keyevent 4
focus standalone_library_back MobileHomeActivity
echo QA11_STANDALONE_LIBRARY_BACK_HOME_PASS

adb shell am force-stop "$PKG" || true
adb shell am start -n "$PKG/com.church.recordmod.WidgetDurationActivity"
focus standalone_widget WidgetDurationActivity
adb shell input keyevent 4
focus standalone_widget_back MobileHomeActivity
echo QA11_STANDALONE_WIDGET_BACK_HOME_PASS

adb logcat -d -v threadtime > qa11-logcat.txt || true
if grep -A 25 'FATAL EXCEPTION' qa11-logcat.txt | grep -q "$PKG";then
  echo QA11_APP_CRASH_FOUND;exit 46
fi
echo QA11_IN_APP_BACK_NAVIGATION_END_TO_END_PASS
