#!/bin/bash
# Manual APK build: aapt2 -> javac -> d8 -> zipalign -> apksigner
# v0.6.1: PebbleKit2 removed (IPC blocked on Honor); notification tap
# broadcasts com.caliperman.scrollpad.LAUNCH_WATCH for MacroDroid.
set -e
export JAVA_HOME="$HOME/workspace/android-tools/jdk21"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="$HOME/workspace/android-tools/android-sdk"
BT="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
APP="$(cd "$(dirname "$0")" && pwd)"
OUT="$HOME/workspace/your_files/scrollpad-v0.6.1.apk"
WORK="$APP/build"
rm -rf "$WORK"; mkdir -p "$WORK/classes" "$WORK/dex" "$WORK/gen"
"$BT/aapt2" compile --dir "$APP/res" -o "$WORK/res.zip"
"$BT/aapt2" link -o "$WORK/app-unsigned.apk" -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" --java "$WORK/gen" \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 21 --version-name 0.6.1 "$WORK/res.zip"
find "$APP/src" "$WORK/gen" -name '*.java' > "$WORK/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" \
  -d "$WORK/classes" @"$WORK/sources.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$WORK/dex" \
  $(find "$WORK/classes" -name '*.class')
cd "$WORK/dex" && zip -q "$WORK/app-unsigned.apk" classes*.dex
"$BT/zipalign" -f 4 "$WORK/app-unsigned.apk" "$WORK/app-aligned.apk"
"$BT/apksigner" sign --ks "$APP/debug.keystore" --ks-pass pass:android \
  --key-pass pass:android --out "$OUT" "$WORK/app-aligned.apk"
"$BT/apksigner" verify --verbose "$OUT" | head -5
"$BT/aapt2" dump badging "$OUT" | head -8
ls -la "$OUT"
