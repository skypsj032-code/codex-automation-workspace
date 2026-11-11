#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd -- "$(dirname -- "$0")" && pwd)"
BASE="$PWD/work"
mkdir -p "$BASE"
BASE="$(cd "$BASE" && pwd)"
APP="$BASE/original.apk"
APKTOOL="$BASE/apktool.jar"
DECODE="$BASE/decoded"
OUT="$BASE/church_tv_mod_pip_background_recording.apk"
EXPECTED_APK="75717f9d41fa9aaaa67c801d0a05756998dea7b48f386270d519bb0beaede2ea"
EXPECTED_APKTOOL="dbf930b076c6b9be08d57c449cacefc3bdd6b71ebd59b3066fc0e1f5b14f9423"
echo "$EXPECTED_APK  $APP" | sha256sum -c -
echo "$EXPECTED_APKTOOL  $APKTOOL" | sha256sum -c -
java -jar "$APKTOOL" d -f -o "$DECODE" "$APP"
python3 "$ROOT/patch.py" "$DECODE"
if [[ -x "$BASE/iconenv/bin/python" ]]; then
  "$BASE/iconenv/bin/python" "$ROOT/render_icons.py" "$DECODE"
else
  python3 "$ROOT/render_icons.py" "$DECODE"
fi
SDK="$ANDROID_HOME"
if [[ ! -d "$SDK/build-tools" ]]; then echo "SDK missing at $SDK" >&2;exit 1;fi
BUILD_TOOLS="$(find "$SDK/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
ANDROID_JAR="$(find "$SDK/platforms" -name android.jar | sort -V | tail -n 1)"
[[ -f "$ANDROID_JAR" ]] || { echo 'android.jar not found' >&2; exit 1; }
mkdir -p "$BASE/classes" "$BASE/dex"
find "$ROOT/src" -name '*.java' -print0 | xargs -0 javac -source 8 -target 8 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$BASE/classes"
find "$BASE/classes" -name '*.class' -print0 | xargs -0 "$BUILD_TOOLS/d8" --min-api 21 --lib "$ANDROID_JAR" --output "$BASE/dex"
test -s "$BASE/dex/classes.dex"
# Install widget XML resources into the decoded APK before aapt2 compilation.
mkdir -p "$DECODE/res"
cp -R "$ROOT/android-res/." "$DECODE/res/"
java -jar "$APKTOOL" b "$DECODE" -o "$BASE/unsigned.apk"
cp "$BASE/dex/classes.dex" "$BASE/classes2.dex"
zip -d "$BASE/unsigned.apk" 'META-INF/*' || true
zip -j "$BASE/unsigned.apk" "$BASE/classes2.dex"
"$BUILD_TOOLS/zipalign" -f -p 4 "$BASE/unsigned.apk" "$BASE/aligned.apk"
KEYSTORE="$BASE/church-mod-signing.jks"
if [[ ! -f "$KEYSTORE" ]];then
  keytool -genkeypair -noprompt -keystore "$KEYSTORE" -storepass 'changeit-recmod' -keypass 'changeit-recmod' -alias recmod -keyalg RSA -keysize 3072 -validity 10950 -dname 'CN=Local Church App Mod, OU=Personal Use, O=User, C=KR'
fi
"$BUILD_TOOLS/apksigner" sign --ks "$KEYSTORE" --ks-key-alias recmod --ks-pass 'pass:changeit-recmod' --key-pass 'pass:changeit-recmod' --out "$OUT" "$BASE/aligned.apk"
"$BUILD_TOOLS/apksigner" verify --verbose --print-certs "$OUT"
[[ -f "$OUT" ]] || exit 1
ls -l "$OUT"
echo "APK_READY=$OUT"
