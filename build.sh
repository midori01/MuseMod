#!/usr/bin/env bash
# Build using SDK tools on Linux or native Android tools in Termux.
set -euo pipefail
cd "$(dirname "$0")"
mode="${1:-debug}"
case "$mode" in debug|release|unsigned) ;; *) echo "Usage: bash build.sh [debug|release|unsigned]" >&2; exit 2 ;; esac
sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
android_jar="${MUSEMOD_ANDROID_JAR:-$sdk_root/platforms/android-35/android.jar}"
[[ -f "$android_jar" ]] || { echo "Set MUSEMOD_ANDROID_JAR to an Android SDK android.jar (API 35 or newer)." >&2; exit 1; }
resolve_tool() {
    if [[ -n "${MUSEMOD_BUILD_TOOLS:-}" ]]; then
        [[ -x "$MUSEMOD_BUILD_TOOLS/$1" ]] || { echo "Missing SDK tool: $1" >&2; return 1; }
        printf '%s\n' "$MUSEMOD_BUILD_TOOLS/$1"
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
mkdir -p "$work/classes" "$work/dex" "$work/gen" dist
python3 scripts/prepare_api.py
dexkit=(build/dependencies/{dexkit,flatbuffers,kotlin}.jar)
api_jar="build/dependencies/libxposed-api-102.jar"
service_jar="build/dependencies/libxposed-service-102.jar"
interface_jar="build/dependencies/libxposed-interface-102.jar"
"$aapt_tool" compile --dir res -o "$work/resources.zip"
"$aapt_tool" link --manifest AndroidManifest.xml -I "$android_jar" --java "$work/gen" -o "$work/unaligned.apk" "$work/resources.zip"
mapfile -d '' sources < <(find src "$work/gen" -name '*.java' -print0)
javac --release 11 -cp "$api_jar:$service_jar:$interface_jar:${dexkit[0]}:${dexkit[1]}:${dexkit[2]}:$android_jar" -d "$work/classes" "${sources[@]}"
mapfile -d '' classes < <(find "$work/classes" -name '*.class' -print0)
"$d8_tool" --release --min-api 29 --lib "$android_jar" --classpath "$api_jar" --output "$work/dex" "${classes[@]}" "$service_jar" "$interface_jar" "${dexkit[@]}"
(cd "$work/dex" && zip -q ../unaligned.apk classes.dex)
zip -q "$work/unaligned.apk" META-INF/xposed/module.prop META-INF/xposed/java_init.list META-INF/xposed/scope.list
(cd build/dependencies && zip -q -0 ../work/unaligned.apk lib/arm64-v8a/libdexkit.so)
unsigned="dist/MuseMod-$version-unsigned.apk"
"$align_tool" -f -p 4 "$work/unaligned.apk" "$unsigned"
if [[ "$mode" != unsigned ]]; then
    bash scripts/sign.sh "$unsigned" "$mode" "$version"
fi
printf 'Built %s\n' "$unsigned"
