#!/usr/bin/env bash
# Release builds require an explicit private key; they never fall back to a debug key.
set -euo pipefail
input="${1:?APK path required}"
mode="${2:?Signing mode required}"
version="${3:?Version required}"
sign_tool="${MWT_BUILD_TOOLS:+$MWT_BUILD_TOOLS/}apksigner"
if [[ "$mode" == release ]]; then
    : "${MWT_KEYSTORE:?Set MWT_KEYSTORE}"
    : "${MWT_KEY_ALIAS:?Set MWT_KEY_ALIAS}"
    : "${MWT_STORE_PASSWORD:?Set MWT_STORE_PASSWORD}"
    : "${MWT_KEY_PASSWORD:?Set MWT_KEY_PASSWORD}"
    output="dist/MuseWidgetTransparent-$version.apk"
elif [[ "$mode" == debug ]]; then
    mkdir -p build
    export MWT_KEYSTORE=build/debug.keystore MWT_KEY_ALIAS=androiddebugkey
    export MWT_STORE_PASSWORD=android MWT_KEY_PASSWORD=android
    if [[ ! -f "$MWT_KEYSTORE" ]]; then
        keytool -genkeypair -keystore "$MWT_KEYSTORE" -alias "$MWT_KEY_ALIAS" \
            -storepass:env MWT_STORE_PASSWORD -keypass:env MWT_KEY_PASSWORD \
            -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug" >/dev/null 2>&1
    fi
    output="dist/MuseWidgetTransparent-$version-debug.apk"
else
    echo "Unknown signing mode: $mode" >&2; exit 2
fi
mkdir -p dist
"$sign_tool" sign --ks "$MWT_KEYSTORE" --ks-key-alias "$MWT_KEY_ALIAS" \
    --ks-pass env:MWT_STORE_PASSWORD --key-pass env:MWT_KEY_PASSWORD --out "$output" "$input"
"$sign_tool" verify "$output"
(cd dist && sha256sum "$(basename "$output")" > "$(basename "$output").sha256")
printf 'Signed %s\n' "$output"
