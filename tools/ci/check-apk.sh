#!/usr/bin/env bash
set -euo pipefail

apk=${3:-androidApp/build/outputs/apk/release/androidApp-release.apk}
tools="$ANDROID_HOME/build-tools/37.0.0"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
badging=$("$tools/aapt2" dump badging "$apk")
manifest=$("$tools/aapt2" dump xmltree "$apk" --file AndroidManifest.xml)
cert=$("$tools/apksigner" verify --print-certs "$apk")
[[ "$badging" == "package: name='app.mewnth' "* && "$badging" != *application-debuggable* ]]
[[ "$manifest" != *TestResultsActivity* && "$manifest" != *PinWidgetActivity* ]]
classes=$("$tools/dexdump" "$apk" | grep 'Class descriptor .*Lapp/mewnth/android/widget/')
for widget in Today Upcoming Month; do
    grep -Fq "app.mewnth.android.widget.${widget}WidgetReceiver" <<< "$manifest"
    grep -Fq "Lapp/mewnth/android/widget/${widget}Widget;" <<< "$classes"
done
revision=$(unzip -p "$apk" META-INF/version-control-info.textproto)
grep -Fq "revision: \"$(git rev-parse HEAD)\"" <<< "$revision"
if [[ $# -gt 0 ]]; then
    [[ "$badging" == *"versionCode='$2' versionName='$1'"* ]] || { echo "Unexpected APK version"; exit 1; }
fi
if [[ ${GITHUB_REF_TYPE:-} == tag || $# -eq 3 ]]; then
    fingerprint=$(awk -F': ' '/certificate SHA-256 digest:/ {print $NF}' <<< "$cert" | sort -u)
    [[ "$fingerprint" =~ ^[0-9a-f]{64}$ && "$fingerprint" == "${MEWNTH_SIGNING_SHA256:?Missing signing certificate pin}" &&
       "$cert" != *'CN=Android Debug'* ]] || { echo "Untrusted signing certificate"; exit 1; }
fi

checksum=$(sha256sum "$apk")
echo "Testing $checksum"
if [[ ${GITHUB_ACTIONS:-} == true ]]; then
    tools/ci/start-emulator.sh
    trap 'adb emu kill >/dev/null || true' EXIT
else
    [[ ${ANDROID_SERIAL:-} == emulator-* ]] || { echo "Select a clean test emulator with ANDROID_SERIAL"; exit 1; }
fi
adb install "$apk"
installed=$(adb shell pm path app.mewnth | tr -d '\r')
installed_hash=$(adb shell sha256sum "${installed#package:}")
[[ "${installed_hash%% *}" == "${checksum%% *}" ]] || { echo "Installed APK differs from build"; exit 1; }
adb logcat -b crash -b events -c
for launch in 1 2; do
    echo "Cold start $launch"
    adb shell am start -S -W -n app.mewnth/.android.MainActivity
    deadline=$((SECONDS + 90))
    screen="no fresh dump"
    while true; do
        adb shell rm -f /sdcard/mewnth.xml
        if timeout 15 adb shell uiautomator dump /sdcard/mewnth.xml &&
            screen=$(timeout 10 adb exec-out cat /sdcard/mewnth.xml | python3 "$(dirname "$0")/launch-screen.py"); then
            if [[ "$screen" == calendar ]]; then break; fi
            echo "Waiting for calendar: $screen"
        fi
        if (( SECONDS > deadline )); then
            echo "The calendar did not open (last screen: $screen)"
            exit 1
        fi
        sleep 2
    done
    sleep 5
    adb shell pidof app.mewnth
done
crashes=$(adb logcat -b crash -b events -d -s AndroidRuntime:E am_crash:I am_anr:I)
if grep -Eq '(Process: |am_(crash|anr).*[, ])app\.mewnth([, :]|$)' <<< "$crashes"; then
    echo "Mewnth crashed or stopped responding"
    exit 1
fi
sha256sum --check <<< "$checksum"
if [[ ${GITHUB_REF_TYPE:-} == tag && $# -eq 2 ]]; then
    mkdir dist
    mv "$apk" "dist/Mewnth-$1.apk"
    cd dist
    printf '%s  %s\n' "${checksum%% *}" "Mewnth-$1.apk" > "Mewnth-$1.apk.sha256"
    sha256sum --check "Mewnth-$1.apk.sha256"
fi
