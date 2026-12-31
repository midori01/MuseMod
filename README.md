# MuseMod

[![Build and release](https://github.com/midori01/MuseMod/actions/workflows/build.yml/badge.svg)](https://github.com/midori01/MuseMod/actions/workflows/build.yml)

An LSPosed module with small tweaks for Muse (`com.facebook.aura`).

## Features

**Transparent widget avatars** (on by default). Muse stores the agent avatar
as an image with a solid black (dark theme) or white (light theme) background,
so its home screen widgets show a box or a circle behind the character. The
module removes that background from the avatar bitmap with feathered edges, and
draws the ask bar widget's avatar without the button colored circle behind it.

**Bottom tabs** (all shown by default). Hide single tabs or the whole tab bar.
On wide screens this also applies to the rail beside the chat. The side panel
still lists every tab.

**Hide side panel button** (off by default). Hides the button on the main chat
page only. Swipe right on the message box to open the side panel. On wide
screens, where the panel sits beside the chat, swipe left to close it.

**Network conversations** (off by default). Adds a "Network · Conversation
history" section between the tabs and the More group of Muse's side panel, with
one row per connection, latest activity first. A row shows the person's name and
the name of their Muse. Up to five rows are shown until expanded. Tapping a row
opens the conversation, and the section is hidden while there are no
connections. Return to Muse to apply a change.

**Images from other Muses** (always on). Works around a bug in Muse for Android,
which looks for some images sent by the other Muse in a Network conversation in
the wrong folder and shows a warning sign. MuseMod points them to the folder
where they are stored.

**Agent files** (off by default). Adds cards for `IDENTITY.md`, `USER.md`,
`AGENTS.md`, `TOOLS.md`, `HEARTBEAT.md` and `ALIGNMENT_SYNTHESIS.md` to the
agent's identity page, next to Muse's own soul and memory cards, and a button
that opens the system files. Files that do not exist get no card.

**Hide call window** (off by default, Android 12+). Leaving Muse during a call
no longer opens the floating window. The call goes on in the background.

**Chat text size** (100% by default). Adjust message and composer text from
80% to 150% of the system font scale. Return to the chat to apply the change.

**Material colors** (off by default, Android 12+). Muse uses dynamic colors
from your wallpaper throughout the app, including chat bubbles, in light and
dark mode. Your chosen chat theme returns when you turn the option off. You can
also pick the Material swatch at the end of the chat theme row in Muse's
Settings > Appearance; picking another color there turns the option off. The
switch here follows when you open MuseMod while Muse is running. Return to Muse
to apply a change made here. The home screen widgets use the same colors for
their background, buttons and cards after you restart Muse.

**Widget transparency** (0% by default). Fades the background of the widgets up
to fully transparent. Buttons, avatars and cards stay solid. The avatar widget
is only a picture, so neither this nor Material colors changes it. Restart Muse
to apply a change.

**Usage indicator** (off by default). Shows a small label above the chat
avatar: a pie with the weekly usage and a star with the extra tokens used, such
as `34% · ✦ 1%`. **Show remaining** switches to a battery and what is left.
**Extra tokens as count** shows the extra tokens as a number, such as `29.75B`.
If Muse provides no readable count, the label shows the percentage. Colors turn
amber at 90% used and red at 100%. **Reset countdown** shows the time until the
weekly reset when available. **Size**, **Transparency** (up to 80%) and
**Vertical position** adjust the label; tap a value to go back to the default. Tap the label to open Muse's usage sheet or long-press to
switch between used and remaining until you change **Show remaining**. If the
avatar is hidden in Muse's settings, the label sits above the agent name, or in
the middle of the header when the name is hidden too. It hides while Muse
enlarges the avatar, as in calls.

**Hide upsell** (off by default). Hides the gift and Upgrade buttons and the
upgrade banners in chats and the side panel. The subscription page stays as
it is.

**Hide prompts** (off by default). Blocks surveys, rating requests, tip cards
and announcements that Muse shows on its own. Voice setup, confirmations, app
updates and cards the agent was asked for still appear.

**Avatar as app icon** (off by default). Shows the agent's custom avatar as
Muse's icon on the home screen and in the app drawer. The launcher draws the
icon, so MuseMod has to run there too. It asks LSPosed for the default launcher
if that is not in its scope yet and restarts it with root. Without root, restart
the launcher yourself. Open MuseMod after changing the avatar, while Muse is
running, to update the icon. It uses the light or dark version of the avatar,
depending on the theme Muse is using at that time. After switching launchers,
turn the option off and on again. The recommended scope lists the launchers of
common brands, ROMs and launcher apps. The HyperOS 4 launcher has no Java code
to hook, so there MuseMod puts the avatar into the theme's custom icons instead,
which needs root. Open MuseMod again after changing the theme. Only Pixel
Launcher and the HyperOS 4 launcher were tested; launchers that take icons from
their own theme may keep the original one.

**Hide call button** (off by default). Hides the phone button and its tooltip
in the chat header while idle. Call controls stay available during a call.

**Hide agent name** and **Hide activity text** (off by default). Hide the
name or activity by the avatar independently in chats, calls and the assistant
overlay. Errors and approval prompts stay visible.

**Name in front of avatar** (off by default). Muse draws the name and activity
label partly behind the avatar. This option draws it in front instead. **Label
transparency** fades the label's background and keeps its text solid.

**MuseMod shortcut**. Tap MuseMod in the side panel header to open the
module settings. If an app hiding tool hides MuseMod from Muse, it opens the
system's app info page instead. When **Update notifications** finds a newer
version, the button turns blue with a dot on the icon and that version below
it. Update from the button at the top of the settings.

**Update notifications** (on by default). When Muse opens, it checks GitHub
for a new MuseMod release at most once every 12 hours. Tap the notification to
open the release page.

**Avatar corners** (a circle by default). Muse cuts the avatar to a circle,
which can hide ears and other corners. This slider goes from a circle down to
an almost square shape in chats, on the agent's page, in the assistant overlay
and in the ask bar widget. The widget changes with its next update.

**Transparent avatar video** (off by default, Android 13 or later). The avatar
in chats and in the assistant overlay is an H.264 idle video without an alpha
channel, on a solid black (dark theme) or white (light theme) disc. The module
keys that color out of the avatar layer with a GPU shader, so whatever is
behind shows through around the character. It also trims the edge by about a
pixel, where the video is blended with the disc, and removes the thin ring on
the agent's page. Muse normally moves a resting avatar to a SurfaceView behind
the window, which no shader can reach, so the option keeps it on its
TextureView. It costs extra GPU while the avatar is on screen and turning it on
takes effect after Muse restarts.

The same option keys the white backdrop of the avatar during a call.

**Recordable calls** (off by default). Muse plays the agent's voice in calls
as voice communication audio, which screen recording cannot capture. The
option plays it as media instead, so recording with device audio includes it.
Call volume then follows the media volume. It applies to calls started after
the change.

The options live in the MuseMod app, which opens from the launcher or from
LSPosed. Its header shows whether the module is active in LSPosed and links to
the latest GitHub release when one is newer than the installed version. When
Muse still runs an older module or needs a restart for a change, the header says
so and highlights **Force stop Muse** (root required). The globe button switches
between English, Simplified Chinese, Traditional Chinese (Taiwan and Hong Kong),
Japanese and Korean.

The header also counts the hooks that installed in Muse. Tap the line to see
the state of each feature and the reason for a failure, for example after a
Muse update. Open Muse once after updating it or MuseMod to refresh the count.

## Install

1. Download the signed APK from [Releases](https://github.com/midori01/MuseMod/releases).
2. Install it and enable **MuseMod** in LSPosed with Muse in its scope
   (preselected). The launchers in the list are only needed for **Avatar as app
   icon**.
3. Open MuseMod, choose the options and tap **Force stop Muse**. Widgets pick
   up changes on their next refresh.

Version 3.1.0 moved to libxposed API 102 and needs an LSPosed build that
supports it. Settings from 3.0.0 are imported once, with root, the first time
MuseMod opens.

Version 2.0.0 renamed the package from `com.midori.musewidgettransparent` to
`com.midori.musemod`. Uninstall Muse Widget Transparent 1.x after installing
MuseMod.

MuseMod uses DexKit on arm64-v8a to find hooks when Muse or MuseMod
changes version. Last tested with Muse 21.0.0.28.138. A Muse update that
changes a feature's implementation can still disable its hooks.

## Build

```sh
bash build.sh            # debug APK in dist/
bash build.sh unsigned   # unsigned APK for external signing
```

Linux needs JDK 17, Android SDK platform 35 and build-tools (set `ANDROID_HOME`,
or `MUSEMOD_ANDROID_JAR` and `MUSEMOD_BUILD_TOOLS`). Termux works with the
`aapt2`, `d8`, `zipalign`, `apksigner` and `openjdk` packages plus an
`android.jar`. The build downloads and verifies libxposed API 102, DexKit,
Kotlin and FlatBuffers. The libxposed API jar is compile-only.

Pushing a `vX.Y.Z` tag that matches `versionName` in `AndroidManifest.xml`
builds, signs and publishes a release.

## License

[MIT](LICENSE). Not affiliated with Meta.
