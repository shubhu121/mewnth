#!/usr/bin/env bash
# Creates and boots a clean emulator, then runs the tour on it.
# Usage: emulator.sh <system image package> <apk> <output folder>
set -euo pipefail
image=$1 apk=$2 out=$3
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"

yes 2>/dev/null | sdkmanager --install "$image" emulator platform-tools >/dev/null || true
echo no | avdmanager create avd --force --name tour --package "$image" --device pixel_7
mkdir -p "$out"
emulator -avd tour -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 -cores 4 \
    >"$out/emulator.log" 2>&1 &
adb wait-for-device
for _ in $(seq 180); do
    [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break
    sleep 2
done
sleep 25
adb shell input keyevent 82
python3 "$(dirname "$0")/tour.py" "$apk" "$out"
