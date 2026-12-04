#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
bash "$root/qa_version_sync.sh"
python3 -m py_compile "$root/patch.py"
python3 -m py_compile "$root/wear/phone-deps.py"
bash "$root/qa_fullscreen_progress.sh"
bash "$root/qa_cover_display.sh"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java com.sun.tools.javac.Main); fi
"${compiler[@]}" -encoding UTF-8 -d "$tmp" \
    "$root/src/com/church/recordmod/SchedulePolicy.java" \
    "$root/src/com/church/recordmod/RecordingNamePolicy.java" \
    "$root/src/com/church/recordmod/SermonResumePolicy.java" \
    "$root/src/com/church/recordmod/PlaybackSource.java" \
    "$root/src/com/church/recordmod/ReplayAutoplay.java" \
    "$root/src/com/church/recordmod/ChurchHttp.java" \
    "$root/src/com/church/recordmod/SearchTrendsPolicy.java" \
    "$root/src/com/church/recordmod/UsageStatsPolicy.java" \
    "$root/src/com/church/recordmod/FoldableScreen.java" \
    "$root/src/com/church/recordmod/SearchRecentHistory.java" \
    "$root/src/com/church/recordmod/RecordingLimitPolicy.java" \
    "$root/src/com/church/recordmod/MpegTsAacDemux.java" \
    "$root/src/com/church/recordmod/AdtsFrames.java" \
    "$root/src/com/church/recordmod/AdtsDuration.java" \
    "$root/tests/SchedulePolicyTest.java" \
    "$root/tests/RecordingNamePolicyTest.java" \
    "$root/tests/SermonPlaybackResumeTest.java" \
    "$root/tests/ReplayAutoplayTest.java" \
    "$root/tests/ChurchHttpTest.java" \
    "$root/tests/SearchTrendsTest.java" \
    "$root/tests/UsageStatsTest.java" \
    "$root/tests/FoldableLayoutTest.java" \
    "$root/tests/SearchRecentHistoryTest.java" \
    "$root/tests/RecordingLimitPolicyTest.java" \
    "$root/tests/MpegTsAacDemuxTest.java" \
    "$root/tests/AdtsDurationTest.java" \
    "$root/tests/MpegTsAacDemuxIntegrationTest.java"
java -cp "$tmp" com.church.recordmod.SchedulePolicyTest
java -cp "$tmp" com.church.recordmod.RecordingNamePolicyTest
java -cp "$tmp" com.church.recordmod.SermonPlaybackResumeTest
java -cp "$tmp" com.church.recordmod.ReplayAutoplayTest
java -cp "$tmp" com.church.recordmod.ChurchHttpTest
java -cp "$tmp" com.church.recordmod.SearchTrendsTest
java -cp "$tmp" com.church.recordmod.UsageStatsTest
java -cp "$tmp" com.church.recordmod.FoldableLayoutTest
java -cp "$tmp" com.church.recordmod.SearchRecentHistoryTest
java -cp "$tmp" com.church.recordmod.RecordingLimitPolicyTest
java -cp "$tmp" com.church.recordmod.MpegTsAacDemuxTest
java -cp "$tmp" com.church.recordmod.AdtsDurationTest
java -cp "$tmp" com.church.recordmod.MpegTsAacDemuxIntegrationTest
echo "JVM_SMOKE_PASS"
