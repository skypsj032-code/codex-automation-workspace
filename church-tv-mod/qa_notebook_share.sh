#!/usr/bin/env bash
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java com.sun.tools.javac.Main); fi
"${compiler[@]}" -encoding UTF-8 -d "$tmp" \
  "$root/src/com/church/recordmod/NotebookPolicy.java" "$root/tests/NotebookPolicyTest.java"
java -cp "$tmp" com.church.recordmod.NotebookPolicyTest
find "$root/tests/notebook-stubs" -name '*.java' -print0 | xargs -0 "${compiler[@]}" -encoding UTF-8 -d "$tmp" \
  "$root/src/com/church/recordmod/AdtsFrames.java" "$root/src/com/church/recordmod/StreamFinalizer.java" \
  "$root/src/com/church/recordmod/NotebookShare.java"
java -cp "$tmp" com.church.recordmod.NotebookRemuxJvmTest
java -cp "$tmp" com.church.recordmod.NotebookShareJvmTest
