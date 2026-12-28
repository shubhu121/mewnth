#!/usr/bin/env bash
set -euo pipefail

export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$HOME/.android/avd"
image='system-images;android-37.0;default;x86_64'
if [[ ${RUNNER_ENVIRONMENT:-} == github-hosted ]]; then
    sudo rm -rf /usr/share/dotnet /opt/ghc /usr/local/.ghcup /usr/share/swift
fi
sudo chmod a+rw /dev/kvm
sdkmanager --install "$image" emulator platform-tools
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd --force --name smoke --package "$image" --device pixel_7
config="$ANDROID_AVD_HOME/smoke.avd/config.ini"
sed -i '/^disk.dataPartition.size/d' "$config"
echo 'disk.dataPartition.size=3G' >> "$config"
log="$RUNNER_TEMP/emulator.log"
emulator -avd smoke -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics \
    -gpu swiftshader_indirect -memory 3072 -cores 2 > "$log" 2>&1 &
pid=$!
until [[ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; do
    if ! kill -0 "$pid" 2>/dev/null || (( SECONDS > 420 )); then
        tail -60 "$log"
        exit 1
    fi
    sleep 3
done
sleep 25
adb shell input keyevent 82
