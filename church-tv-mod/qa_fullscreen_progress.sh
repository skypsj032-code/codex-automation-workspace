#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java com.sun.tools.javac.Main); fi
"${compiler[@]}" -encoding UTF-8 -d "$tmp" \
    "$root/src/com/church/recordmod/FullscreenGesturePolicy.java" \
    "$root/src/com/church/recordmod/RecordingProgress.java" \
    "$root/src/com/church/recordmod/RecordingShortcutPolicy.java" \
    "$root/src/com/church/recordmod/PlaybackSource.java" \
    "$root/tests/FullscreenGesturePolicyTest.java" \
    "$root/tests/RecordingProgressTest.java" \
    "$root/tests/RecordingShortcutPolicyTest.java" \
    "$root/tests/PlaybackSourceTest.java"
for test in FullscreenGesturePolicyTest RecordingProgressTest RecordingShortcutPolicyTest PlaybackSourceTest; do
    java -cp "$tmp" "com.church.recordmod.$test"
done
