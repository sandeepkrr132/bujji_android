#!/usr/bin/env bash
set -euo pipefail
image='system-images;android-35;google_apis;x86_64'
test -c /dev/kvm
sdkmanager --install emulator "$image"
echo no | avdmanager create avd --force --name bujji-qa --package "$image"
"$ANDROID_HOME/emulator/emulator" -avd bujji-qa -no-window -no-snapshot -no-audio -gpu swiftshader_indirect -accel on > "$RUNNER_TEMP/bujji-emulator.log" 2>&1 &
emu=$!
trap 'adb emu kill >/dev/null 2>&1 || true; kill "$emu" 2>/dev/null || true' EXIT
if ! timeout 210 bash -c 'adb wait-for-device; until [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" == 1 ]]; do sleep 3; done'; then
  tail -80 "$RUNNER_TEMP/bujji-emulator.log"; exit 1
fi
adb shell input keyevent 82
latest=app/build/outputs/apk/debug/app-debug.apk
probe=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
if [[ -s "${BASELINE_APK:-}" ]]; then
  "$ANDROID_HOME/build-tools/35.0.0/apksigner" sign \
    --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --ks-key-alias androiddebugkey \
    --out "$RUNNER_TEMP/bujji-previous.apk" "$BASELINE_APK"
  adb install -g "$RUNNER_TEMP/bujji-previous.apk"
  adb shell dumpsys package org.bujji.voice | grep -F 'versionCode=39' >/dev/null
  adb install -r -g "$latest"
  expected=$("$ANDROID_HOME/build-tools/35.0.0/aapt" dump badging "$latest" | awk -F"'" 'NR==1{print $4}')
  [[ "$expected" =~ ^[0-9]+$ ]] && (( expected > 39 ))
  adb shell dumpsys package org.bujji.voice | grep -E "versionCode=${expected}([[:space:]]|$)" >/dev/null
  echo "APK 39 -> $expected Android update passed with CI test signing key"
else
  adb install -g "$latest"
fi
adb install -t "$probe"
adb shell am instrument -w org.bujji.voice.test/org.bujji.voice.VoiceQaInstrumentation | tee "$RUNNER_TEMP/bujji-android-qa.log"
grep -q '^BUJJI_ANDROID_QA_PASS' "$RUNNER_TEMP/bujji-android-qa.log"
