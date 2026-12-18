#!/usr/bin/env bash
# Release builds require an explicit private key; they never fall back to a debug key.
set -euo pipefail
input="${1:?APK path required}"
mode="${2:?Signing mode required}"
version="${3:?Version required}"
sign_tool="${MUSEMOD_BUILD_TOOLS:+$MUSEMOD_BUILD_TOOLS/}apksigner"
if [[ "$mode" == release ]]; then
    : "${MUSEMOD_KEYSTORE:?Set MUSEMOD_KEYSTORE}"
    : "${MUSEMOD_KEY_ALIAS:?Set MUSEMOD_KEY_ALIAS}"
    : "${MUSEMOD_STORE_PASSWORD:?Set MUSEMOD_STORE_PASSWORD}"
    : "${MUSEMOD_KEY_PASSWORD:?Set MUSEMOD_KEY_PASSWORD}"
    output="dist/MuseMod-$version.apk"
elif [[ "$mode" == debug ]]; then
    mkdir -p build
    export MUSEMOD_KEYSTORE=build/debug.keystore MUSEMOD_KEY_ALIAS=androiddebugkey
    export MUSEMOD_STORE_PASSWORD=android MUSEMOD_KEY_PASSWORD=android
    if [[ ! -f "$MUSEMOD_KEYSTORE" ]]; then
        keytool -genkeypair -keystore "$MUSEMOD_KEYSTORE" -alias "$MUSEMOD_KEY_ALIAS" \
            -storepass:env MUSEMOD_STORE_PASSWORD -keypass:env MUSEMOD_KEY_PASSWORD \
            -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug" >/dev/null 2>&1
    fi
    output="dist/MuseMod-$version-debug.apk"
else
    echo "Unknown signing mode: $mode" >&2; exit 2
fi
mkdir -p dist
"$sign_tool" sign --ks "$MUSEMOD_KEYSTORE" --ks-key-alias "$MUSEMOD_KEY_ALIAS" \
    --ks-pass env:MUSEMOD_STORE_PASSWORD --key-pass env:MUSEMOD_KEY_PASSWORD --out "$output" "$input"
"$sign_tool" verify "$output"
(cd dist && sha256sum "$(basename "$output")" > "$(basename "$output").sha256")
printf 'Signed %s\n' "$output"
