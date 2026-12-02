#!/usr/bin/env bash
# JVM heuristic check for Z Flip class cover (~360dp square). Emulator hint: 720x748 px.
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java com.sun.tools.javac.Main); fi
"${compiler[@]}" -encoding UTF-8 -d "$tmp" \
  "$root/src/com/church/recordmod/FoldableScreen.java" \
  "$root/src/com/church/recordmod/FoldableCoverScreen.java" \
  "$root/tests/FoldableCoverScreenTest.java"
java -cp "$tmp" com.church.recordmod.FoldableCoverScreenTest
echo "COVER_QA_PASS (emulator: adb shell wm size 720x748 for ~1:1 cover layout)"