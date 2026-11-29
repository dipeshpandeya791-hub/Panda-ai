#!/usr/bin/env bash
# Starts a headless emulator on a CI machine and runs tools/smoke_test.py against an APK.
# Usage: run_emulator_test.sh <api-level> <apk>
set -euo pipefail
API="$1"
APK="$2"
IMAGE="system-images;android-${API};google_apis;x86_64"
SDKMANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
AVDMANAGER="$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager"

set +o pipefail
yes | "$SDKMANAGER" --licenses >/dev/null
set -o pipefail
"$SDKMANAGER" "platform-tools" "emulator" "$IMAGE" >/dev/null
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | "$AVDMANAGER" create avd --force -n spanda -k "$IMAGE" -d pixel_5

emulator -avd spanda -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -no-snapshot -memory 3072 \
  >/tmp/emulator.log 2>&1 &
EMULATOR=$!
trap 'adb emu kill >/dev/null 2>&1 || true; kill $EMULATOR >/dev/null 2>&1 || true' EXIT

if ! timeout 420 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 3; done'; then
  echo "The emulator did not start"
  tail -50 /tmp/emulator.log
  exit 1
fi
sleep 20
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell input keyevent 82
python3 tools/smoke_test.py "$APK"
