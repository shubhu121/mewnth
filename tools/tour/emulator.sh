#!/usr/bin/env bash
# Creates and boots a clean emulator, then runs the tour on it.
# Usage: emulator.sh <system image package> <apk> <output folder> [older apk]
set -euo pipefail
image=$1 apk=$2 out=$3 older=${4:-}
export ANDROID_AVD_HOME="${ANDROID_AVD_HOME:-$HOME/.android/avd}"
mkdir -p "$ANDROID_AVD_HOME"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"

yes 2>/dev/null | sdkmanager --install "$image" emulator platform-tools >/dev/null || true
echo no | avdmanager create avd --force --name tour --package "$image" --device pixel_7
config="$ANDROID_AVD_HOME/tour.avd/config.ini"
sed -i '/^disk.dataPartition.size/d; /^hw.lcd.\(width\|height\|density\)/d' "$config"
# A 19.5:9 phone, with fewer pixels than usual because they are drawn without a graphics card.
printf '%s\n' 'disk.dataPartition.size=3G' 'hw.lcd.width=720' 'hw.lcd.height=1560' 'hw.lcd.density=280' >>"$config"
mkdir -p "$out"
emulator -avd tour -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics -gpu swiftshader_indirect -memory 4096 -cores 4 ${EMULATOR_FLAGS:-} \
    >"$out/emulator.log" 2>&1 &
booted() { [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; }
deadline=$((SECONDS + ${BOOT_SECONDS:-420}))
until booted; do
    if ! kill -0 $! 2>/dev/null || [ $SECONDS -gt $deadline ]; then
        echo "The emulator did not boot"
        cat "$out/emulator.log"
        exit 1
    fi
    sleep 3
done
sleep 25
adb shell input keyevent 82
python3 "$(dirname "$0")/tour.py" "$apk" "$out" $older
