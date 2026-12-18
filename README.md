# Muse Widget Transparent

[![Build and release](https://github.com/midori01/MuseWidgetTransparent/actions/workflows/build.yml/badge.svg)](https://github.com/midori01/MuseWidgetTransparent/actions/workflows/build.yml)

An LSPosed module that blends the agent avatar into the home screen widgets of
Muse (`com.facebook.aura`).

Muse stores the avatar as an image with a solid black (dark theme) or white
(light theme) background, so its widgets show a box or a circle behind the
character. The module:

- removes that solid background from the avatar bitmap the widgets load, with
  feathered edges, in both themes;
- draws the ask bar widget's avatar without the button colored circle behind
  it, while its mic and compose buttons keep their own backgrounds.

## Install

1. Download the signed APK from [Releases](https://github.com/midori01/MuseWidgetTransparent/releases).
2. Install it and enable **Muse Widget Transparent** in LSPosed with Muse in its
   scope (preselected).
3. Force stop Muse. The widgets pick up the change on their next update; remove
   and re-add a widget to apply it right away.

Verified with Muse 20.0.0.22 and 20.0.0.26 on a Pixel 10 Pro Fold (Android 17)
and a Xiaomi 17 Ultra, using LSPosed with the legacy Xposed API. Other Muse
versions may rename the hooked classes.

The avatar inside the app and in the assistant overlay is an H.264 idle video
without an alpha channel, so it is left unchanged.

## Build

```sh
bash build.sh            # debug APK in dist/
bash build.sh unsigned   # unsigned APK for external signing
```

Linux needs JDK 17, Android SDK platform 35 and build-tools (set `ANDROID_HOME`,
or `MWT_ANDROID_JAR` and `MWT_BUILD_TOOLS`). Termux works with the `aapt2`,
`d8`, `zipalign`, `apksigner` and `openjdk` packages plus an `android.jar`.
The Xposed API jar is downloaded at build time, checksum verified and used for
compilation only.

Pushing a `vX.Y.Z` tag that matches `versionName` in `AndroidManifest.xml`
builds, signs and publishes a release.

## License

[MIT](LICENSE). Not affiliated with Meta.
