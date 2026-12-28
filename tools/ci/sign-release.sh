#!/usr/bin/env bash
set -euo pipefail

: "${MEWNTH_KEYSTORE_BASE64:?Missing release keystore}"
: "${MEWNTH_KEYSTORE_PASSWORD:?Missing keystore password}"
: "${MEWNTH_KEY_ALIAS:?Missing signing alias}"
: "${MEWNTH_KEY_PASSWORD:?Missing key password}"

umask 077
private=$(mktemp -d "${RUNNER_TEMP:?}/mewnth.XXXXXXXX")
trap 'rm -rf "$private"' EXIT
export MEWNTH_KEYSTORE="$private/release.keystore"
printf '%s' "$MEWNTH_KEYSTORE_BASE64" | base64 --decode > "$MEWNTH_KEYSTORE"
unset MEWNTH_KEYSTORE_BASE64
./gradlew --no-daemon --no-configuration-cache --no-build-cache --max-workers=2 \
    -Pkotlin.compiler.execution.strategy=in-process -PsignUpdate=true :androidApp:assembleRelease \
    > "$private/build.log" 2>&1 || {
    echo "Signed build failed. Check the protected keystore, alias and passwords, and the main build." >&2
    exit 1
}
