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
A value turns amber from 90% and red at 100%. Tapping the label opens Muse's
usage sheet.

**Transparent avatar video** (off by default). The avatar in chats and in the
assistant overlay is an H.264 idle video without an alpha channel, on a solid
black (dark theme) or white (light theme) disc. The module keys that color out
of the avatar layer with a GPU shader, so whatever is behind shows through
around the character. Muse normally moves a resting avatar to a SurfaceView
behind the window, which no shader can reach, so the option keeps it on its
TextureView. It costs extra GPU while the avatar is on screen and takes effect
after Muse restarts.

The same option keys the white backdrop of the avatar during a call.

**Recordable calls** (off by default). Muse plays the agent's voice in calls
as voice communication audio, which screen recording cannot capture. The
option plays it as media instead, so recording with device audio includes it.
Call volume then follows the media volume. It applies to calls started after
the change.

The options live in the MuseMod app, which opens from the launcher or from
LSPosed. It also has a **Force stop Muse** shortcut (root required) to restart
Muse after installing or updating the module. Its header shows whether the
module is active in LSPosed and links to the latest GitHub release when one is
newer than the installed version.

## Install

1. Download the signed APK from [Releases](https://github.com/midori01/MuseMod/releases).
2. Install it and enable **MuseMod** in LSPosed with Muse in its scope
   (preselected).
3. Open MuseMod, choose the options and tap **Force stop Muse**. Widgets pick
   up changes on their next refresh.

Version 3.1.0 moved to libxposed API 102 and needs an LSPosed build that
supports it. Settings from 3.0.0 are imported once, with root, the first time
MuseMod opens.

Version 2.0.0 renamed the package from `com.midori.musewidgettransparent` to
`com.midori.musemod`. Uninstall Muse Widget Transparent 1.x after installing
MuseMod.

This build targets Muse 21.0.0.12.138. Other Muse versions may rename the
hooked classes. The previous build was verified with Muse 20.0.0.26 on a
Pixel 10 Pro Fold (Android 17) using LSPosed with libxposed API 102. Widget
avatars were also verified on a Xiaomi 17 Ultra with 1.x.

## Build

```sh
bash build.sh            # debug APK in dist/
bash build.sh unsigned   # unsigned APK for external signing
```

Linux needs JDK 17, Android SDK platform 35 and build-tools (set `ANDROID_HOME`,
or `MUSEMOD_ANDROID_JAR` and `MUSEMOD_BUILD_TOOLS`). Termux works with the
`aapt2`, `d8`, `zipalign`, `apksigner` and `openjdk` packages plus an
`android.jar`. The libxposed API 102 artifacts are downloaded at build time, checksum verified
and used for compilation only.

Pushing a `vX.Y.Z` tag that matches `versionName` in `AndroidManifest.xml`
builds, signs and publishes a release.

## License

[MIT](LICENSE). Not affiliated with Meta.
