#!/usr/bin/env bash
set -euo pipefail
image='system-images;android-35;google_apis;x86_64'
test -c /dev/kvm
sdkmanager --install emulator "$image"
export ANDROID_AVD_HOME="$RUNNER_TEMP/bujji-avds"
mkdir -p "$ANDROID_AVD_HOME"
printf 'no\n' | avdmanager create avd --force --name bujji-qa --package "$image" --path "$ANDROID_AVD_HOME/bujji-qa.avd"
test -f "$ANDROID_AVD_HOME/bujji-qa.avd/config.ini"
# Some SDK installations use a different Android preferences root for the .ini.
printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-35\n' "$ANDROID_AVD_HOME/bujji-qa.avd" > "$ANDROID_AVD_HOME/bujji-qa.ini"
"$ANDROID_HOME/emulator/emulator" -list-avds | grep -x 'bujji-qa'
"$ANDROID_HOME/emulator/emulator" -avd bujji-qa -no-window -no-snapshot -no-audio -gpu swiftshader_indirect -accel on > "$RUNNER_TEMP/bujji-emulator.log" 2>&1 &
emu=$!
trap 'adb emu kill >/dev/null 2>&1 || true; kill "$emu" 2>/dev/null || true' EXIT
if ! timeout 210 bash -c 'adb wait-for-device; until [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" == 1 ]]; do sleep 3; done'; then
  tail -80 "$RUNNER_TEMP/bujji-emulator.log"; exit 1
fi
adb shell input keyevent 82
latest=app/build/outputs/apk/debug/app-debug.apk
probe=app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
# Use one disposable test key for baseline, app and instrumentation, independent of SDK home.
ci_key="$RUNNER_TEMP/bujji-test.p12"
keytool -genkeypair -keystore "$ci_key" -storetype PKCS12 -storepass android \
  -keyalg RSA -keysize 2048 -validity 5 -alias qa -dname 'CN=Bujji CI Test Only'
ci_sign() {
  "$ANDROID_HOME/build-tools/35.0.0/apksigner" sign --ks "$ci_key" --ks-pass pass:android \
    --ks-key-alias qa --out "$2" "$1"
}
ci_sign "$latest" "$RUNNER_TEMP/bujji-latest.apk"
ci_sign "$probe" "$RUNNER_TEMP/bujji-probe.apk"
if [[ -s "${BASELINE_APK:-}" ]]; then
  ci_sign "$BASELINE_APK" "$RUNNER_TEMP/bujji-previous.apk"
  adb install -g "$RUNNER_TEMP/bujji-previous.apk"
  adb shell dumpsys package org.bujji.voice | grep -F 'versionCode=44' >/dev/null
  adb install -r -g "$RUNNER_TEMP/bujji-latest.apk"
  expected=$("$ANDROID_HOME/build-tools/35.0.0/aapt" dump badging "$latest" | awk -F"'" 'NR==1{print $4}')
  [[ "$expected" =~ ^[0-9]+$ ]] && (( expected > 44 ))
  adb shell dumpsys package org.bujji.voice | grep -E "versionCode=${expected}([[:space:]]|$)" >/dev/null
  echo "APK 44 -> $expected Android update passed with CI test signing key"
else
  adb install -g "$RUNNER_TEMP/bujji-latest.apk"
fi
# Exercise a user who allows mic/SMS but declines Phone and Contacts.
adb shell pm revoke org.bujji.voice android.permission.CALL_PHONE
adb shell pm revoke org.bujji.voice android.permission.READ_CONTACTS
adb install -t "$RUNNER_TEMP/bujji-probe.apk"
if ! adb shell am instrument -w org.bujji.voice.test/org.bujji.voice.VoiceQaInstrumentation | tee "$RUNNER_TEMP/bujji-android-qa.log" ||
   ! grep -q '^BUJJI_ANDROID_QA_PASS' "$RUNNER_TEMP/bujji-android-qa.log"; then
  adb logcat -b crash -d -t 100 || true
  exit 1
fi
# A separate Android launch with Android's large-text preference enabled.
adb shell settings put system font_scale 2.0
adb shell am force-stop org.bujji.voice
adb shell am start -W -n org.bujji.voice/.MainActivity
adb shell uiautomator dump /sdcard/bujji-large.xml
adb pull /sdcard/bujji-large.xml "$RUNNER_TEMP/bujji-large.xml"
python3 - "$RUNNER_TEMP/bujji-large.xml" <<'PYUI'
import re,sys,xml.etree.ElementTree as ET
root=ET.parse(sys.argv[1]).getroot()
buttons=[n for n in root.iter("node") if n.get("class")=="android.widget.Button" and n.get("clickable")=="true"]
labels=[n for n in buttons if n.get("text","").startswith("మాట్లాడటానికి")]
def height(n):
    x1,y1,x2,y2=map(int,re.findall(r"-?\d+",n.get("bounds")))
    return y2-y1
assert labels and height(labels[0])>0,"Large-text start button must remain discoverable and visible"
assert any(n.get("content-desc")=="Caregiver settings" for n in buttons),"Settings button must have an accessible name"
assert any("ఏం విన్నది?" in n.get("text","") and height(n)>0 for n in buttons),"Voice trace button visible at large text"
print("Large-text home: start button visible and caregiver settings labelled")
PYUI
