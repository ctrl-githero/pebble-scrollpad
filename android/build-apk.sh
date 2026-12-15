#!/bin/bash
# Manual APK build: aapt2 -> javac -> d8 -> zipalign -> apksigner
# v0.6.3: PebbleKit2 startApp restored with full deps (v0.5.x failure
# was missing coroutines-android, not Honor); MacroDroid = fallback only.
set -e
export JAVA_HOME="$HOME/workspace/android-tools/jdk21"
export PATH="$JAVA_HOME/bin:$PATH"
SDK="$HOME/workspace/android-tools/android-sdk"
BT="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
APP="$(cd "$(dirname "$0")" && pwd)"
OUT="$HOME/workspace/your_files/scrollpad-v0.6.4.apk"
WORK="$APP/build"
rm -rf "$WORK"; mkdir -p "$WORK/classes" "$WORK/dex" "$WORK/gen"

# --- PebbleKit2 startApp dependency set (probe v0.1.3 verified) ---
# Missing kotlinx-coroutines-android was the real v0.5.1/v0.5.2
# "no callback" cause (Main dispatcher missing), NOT Honor IPC.
LIBS="$HOME/workspace/pebble-video-remote/android/libs"
PROBE_LIBS="$HOME/workspace/brainrot-brake/probe/libs"
mkdir -p "$WORK/aar"
for a in client-1.3.2 client-java-1.3.2 common-1.3.2 datastore-android-1.1.7 datastore-core-android-1.1.7 datastore-preferences-android-1.1.7 core-1.17.0 core-ktx-1.17.0 lifecycle-runtime-2.6.2 lifecycle-livedata-core-2.6.2 lifecycle-process-2.6.2 lifecycle-service-2.6.2 lifecycle-viewmodel-2.6.2 lifecycle-viewmodel-savedstate-2.6.2 savedstate-1.2.1 savedstate-ktx-1.2.1 versionedparcelable-1.1.0 interpolator-1.0.0 tracing-1.2.0 core-viewtree-1.0.0 annotation-experimental-1.4.1; do
  unzip -qo "$LIBS/$a.aar" classes.jar -d "$WORK/aar" && mv "$WORK/aar/classes.jar" "$WORK/aar/$a.jar"
done
for a in kermit-android-2.0.4 kermit-core-android-2.0.4 startup-runtime-1.2.0; do
  unzip -qo "$PROBE_LIBS/$a.aar" classes.jar -d "$WORK/aar" && mv "$WORK/aar/classes.jar" "$WORK/aar/$a.jar"
done
CP="$ANDROID_JAR:$LIBS/client-api-1.3.2.jar:$LIBS/common-api-1.3.2.jar:$WORK/aar/client-1.3.2.jar:$WORK/aar/client-java-1.3.2.jar:$WORK/aar/common-1.3.2.jar:$LIBS/kotlin-stdlib-2.4.0.jar:$LIBS/kotlinx-coroutines-core-jvm-1.10.2.jar:$LIBS/annotation-1.9.1.jar"

"$BT/aapt2" compile --dir "$APP/res" -o "$WORK/res.zip"
"$BT/aapt2" link -o "$WORK/app-unsigned.apk" -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" --java "$WORK/gen" \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code 24 --version-name 0.6.4 "$WORK/res.zip"
find "$APP/src" "$WORK/gen" -name '*.java' > "$WORK/sources.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "$CP" \
  -d "$WORK/classes" @"$WORK/sources.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$WORK/dex" \
  $(find "$WORK/classes" -name '*.class') \
  "$LIBS/client-api-1.3.2.jar" "$LIBS/common-api-1.3.2.jar" \
  "$WORK/aar/client-1.3.2.jar" "$WORK/aar/client-java-1.3.2.jar" "$WORK/aar/common-1.3.2.jar" \
  "$WORK/aar/datastore-android-1.1.7.jar" "$WORK/aar/datastore-core-android-1.1.7.jar" "$LIBS/datastore-preferences-core-jvm-1.1.7.jar" "$LIBS/datastore-core-okio-jvm-1.1.7.jar" \
  "$WORK/aar/datastore-preferences-android-1.1.7.jar" \
  "$LIBS/kotlin-stdlib-2.4.0.jar" "$LIBS/kotlinx-coroutines-core-jvm-1.10.2.jar" "$PROBE_LIBS/kotlinx-coroutines-android-1.10.2.jar" \
  "$WORK/aar/kermit-android-2.0.4.jar" "$WORK/aar/kermit-core-android-2.0.4.jar" \
  "$LIBS/okio-jvm-3.9.1.jar" "$LIBS/annotation-1.7.0.jar" \
  "$LIBS/collection-jvm-1.4.2.jar" "$LIBS/concurrent-futures-1.0.0.jar" "$LIBS/datastore-preferences-proto-1.1.7.jar" "$LIBS/datastore-preferences-external-protobuf-1.1.7.jar" "$PROBE_LIBS/listenablefuture-1.0.jar" \
  "$WORK/aar/core-1.17.0.jar" "$WORK/aar/core-ktx-1.17.0.jar" \
  "$WORK/aar/lifecycle-runtime-2.6.2.jar" "$WORK/aar/lifecycle-livedata-core-2.6.2.jar" "$WORK/aar/lifecycle-process-2.6.2.jar" "$WORK/aar/lifecycle-service-2.6.2.jar" "$WORK/aar/lifecycle-viewmodel-2.6.2.jar" "$WORK/aar/lifecycle-viewmodel-savedstate-2.6.2.jar" \
  "$WORK/aar/savedstate-1.2.1.jar" "$WORK/aar/savedstate-ktx-1.2.1.jar" "$WORK/aar/versionedparcelable-1.1.0.jar" "$WORK/aar/interpolator-1.0.0.jar" "$WORK/aar/tracing-1.2.0.jar" "$WORK/aar/core-viewtree-1.0.0.jar" "$WORK/aar/annotation-experimental-1.4.1.jar" \
  "$LIBS/lifecycle-common-2.6.2.jar" "$LIBS/lifecycle-common-java8-2.6.2.jar" "$LIBS/core-common-2.1.0.jar" "$LIBS/annotation-1.8.1.jar" "$LIBS/annotation-jvm-1.8.1.jar" "$LIBS/collection-ktx-1.4.2.jar" "$WORK/aar/startup-runtime-1.2.0.jar"
cd "$WORK/dex" && zip -q "$WORK/app-unsigned.apk" classes*.dex
# coroutines-android ServiceLoader entries must live in APK, not dex
mkdir -p "$WORK/svc/META-INF/services"
unzip -qo "$PROBE_LIBS/kotlinx-coroutines-android-1.10.2.jar" 'META-INF/services/*' -d "$WORK/svc"
cd "$WORK/svc" && zip -q "$WORK/app-unsigned.apk" META-INF/services/*
"$BT/zipalign" -f 4 "$WORK/app-unsigned.apk" "$WORK/app-aligned.apk"
"$BT/apksigner" sign --ks "$APP/debug.keystore" --ks-pass pass:android \
  --key-pass pass:android --out "$OUT" "$WORK/app-aligned.apk"
"$BT/apksigner" verify --verbose "$OUT" | head -5
"$BT/aapt2" dump badging "$OUT" | head -8
ls -la "$OUT"
