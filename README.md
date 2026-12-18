# MuseMod

[![Build and release](https://github.com/midori01/MuseMod/actions/workflows/build.yml/badge.svg)](https://github.com/midori01/MuseMod/actions/workflows/build.yml)

An LSPosed module with small tweaks for Muse (`com.facebook.aura`).

## Features

**Transparent widget avatars** (on by default). Muse stores the agent avatar
as an image with a solid black (dark theme) or white (light theme) background,
so its home screen widgets show a box or a circle behind the character. The
module removes that background from the avatar bitmap with feathered edges, and
draws the ask bar widget's avatar without the button colored circle behind it.

**Usage indicator** (off by default). Shows a small `Week 100% · Extra 1%`
label above the avatar in chats: the plan usage and the extra token usage that
Muse lists in Settings. It reads Muse's own subscription data, refreshes it at
most once a minute while a chat is open, and follows the light and dark themes.

Both options live in the MuseMod app, which opens from the launcher or from
LSPosed. It also has a **Force stop Muse** shortcut (root required) to restart
Muse after installing or updating the module.

The avatar inside chats and in the assistant overlay is an H.264 idle video
without an alpha channel, so its background is left unchanged.

## Install

1. Download the signed APK from [Releases](https://github.com/midori01/MuseMod/releases).
2. Install it and enable **MuseMod** in LSPosed with Muse in its scope
   (preselected).
3. Open MuseMod, choose the options and tap **Force stop Muse**. Widgets pick
   up changes on their next refresh.

Version 2.0.0 renamed the package from `com.midori.musewidgettransparent` to
`com.midori.musemod`. Uninstall Muse Widget Transparent 1.x after installing
MuseMod.

Verified with Muse 20.0.0.26 on a Pixel 10 Pro Fold (Android 17), using LSPosed
with the legacy Xposed API. Widget avatars were also verified on a Xiaomi
17 Ultra with 1.x. Other Muse versions may rename the hooked classes.

## Build

```sh
bash build.sh            # debug APK in dist/
bash build.sh unsigned   # unsigned APK for external signing
```

Linux needs JDK 17, Android SDK platform 35 and build-tools (set `ANDROID_HOME`,
or `MUSEMOD_ANDROID_JAR` and `MUSEMOD_BUILD_TOOLS`). Termux works with the
`aapt2`, `d8`, `zipalign`, `apksigner` and `openjdk` packages plus an
`android.jar`. The Xposed API jar is downloaded at build time, checksum verified
and used for compilation only.

Pushing a `vX.Y.Z` tag that matches `versionName` in `AndroidManifest.xml`
builds, signs and publishes a release.

## License

[MIT](LICENSE). Not affiliated with Meta.
