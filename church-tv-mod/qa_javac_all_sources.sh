#!/usr/bin/env bash
# Compile every phone mod Java source against android.jar (same set as build_linux.sh, without Wear symbol stubs).
set -euo pipefail
root="$(cd -- "$(dirname -- "$0")" && pwd)"
SDK="${ANDROID_HOME:-}"
if [[ -z "$SDK" || ! -d "$SDK/platforms" ]]; then
  echo "ANDROID_HOME with platforms is required" >&2
  exit 1
fi
ANDROID_JAR="$(find "$SDK/platforms" -name android.jar | sort -V | tail -n 1)"
[[ -f "$ANDROID_JAR" ]] || { echo "android.jar not found under $SDK/platforms" >&2; exit 1; }
LIBS="$root/wear/build/phone-wear-libraries"
if [[ ! -d "$LIBS" ]] || [[ -z "$(find "$LIBS" -maxdepth 1 \( -name '*.aar' -o -name '*.jar' \) -print -quit)" ]]; then
  if [[ -x "$root/wear/gradlew" ]]; then
    "$root/wear/gradlew" -p "$root/wear" -q copyPhoneWearLibraries
  elif command -v gradle >/dev/null 2>&1; then
    gradle -p "$root/wear" -q copyPhoneWearLibraries
  else
    echo "Wear libraries missing; run: church-tv-mod/wear/gradlew -p church-tv-mod/wear copyPhoneWearLibraries" >&2
    exit 1
  fi
fi
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
WEAR_JAR="$tmp/phone-wear.jar"
mkdir -p "$tmp/decoded/res"
python3 "$root/wear/phone-deps.py" stage "$LIBS" "$tmp/decoded" "$WEAR_JAR"
[[ -s "$WEAR_JAR" ]] || { echo "phone-wear.jar not built from Wear AARs/jars" >&2; exit 1; }
if command -v javac >/dev/null; then compiler=(javac); else compiler=(java com.sun.tools.javac.Main); fi
mapfile -d '' sources < <(find "$root/src" "$root/wear/src/shared/java" -name '*.java' -print0)
"${compiler[@]}" -source 8 -target 8 -encoding UTF-8 -cp "$ANDROID_JAR:$WEAR_JAR" -d "$tmp" "${sources[@]}"
class_count="$(find "$tmp" -name '*.class' | wc -l | tr -d ' ')"
echo "JAVAC_ALL_SOURCES_PASS classes=$class_count jar=$ANDROID_JAR"