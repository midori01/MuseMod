#!/usr/bin/env bash
# Build using SDK tools on Linux or native Android tools in Termux.
set -euo pipefail
cd "$(dirname "$0")"
mode="${1:-debug}"
case "$mode" in debug|release|unsigned) ;; *) echo "Usage: bash build.sh [debug|release|unsigned]" >&2; exit 2 ;; esac
sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
android_jar="${MWT_ANDROID_JAR:-$sdk_root/platforms/android-35/android.jar}"
[[ -f "$android_jar" ]] || { echo "Set MWT_ANDROID_JAR to an Android SDK android.jar (API 35 or newer)." >&2; exit 1; }
resolve_tool() {
    if [[ -n "${MWT_BUILD_TOOLS:-}" ]]; then
        [[ -x "$MWT_BUILD_TOOLS/$1" ]] || { echo "Missing SDK tool: $1" >&2; return 1; }
        printf '%s\n' "$MWT_BUILD_TOOLS/$1"
    else
        command -v "$1"
    fi
}
d8_tool="$(resolve_tool d8)"
aapt_tool="$(resolve_tool aapt2)"
align_tool="$(resolve_tool zipalign)"
version="$(python3 scripts/version.py)"
work="build/work"
rm -rf "$work"
mkdir -p "$work/classes" "$work/dex" dist
python3 scripts/prepare_api.py
api_jar="build/dependencies/xposed-api-82.jar"
mapfile -d '' sources < <(find src -name '*.java' -print0)
javac --release 11 -cp "$api_jar:$android_jar" -d "$work/classes" "${sources[@]}"
mapfile -d '' classes < <(find "$work/classes" -name '*.class' -print0)
"$d8_tool" --release --min-api 29 --lib "$android_jar" --classpath "$api_jar" --output "$work/dex" "${classes[@]}"
"$aapt_tool" compile --dir res -o "$work/resources.zip"
"$aapt_tool" link --manifest AndroidManifest.xml -I "$android_jar" -A assets -o "$work/unaligned.apk" "$work/resources.zip"
(cd "$work/dex" && zip -q ../unaligned.apk classes.dex)
unsigned="dist/MuseWidgetTransparent-$version-unsigned.apk"
"$align_tool" -f 4 "$work/unaligned.apk" "$unsigned"
if [[ "$mode" != unsigned ]]; then
    bash scripts/sign.sh "$unsigned" "$mode" "$version"
fi
printf 'Built %s\n' "$unsigned"
