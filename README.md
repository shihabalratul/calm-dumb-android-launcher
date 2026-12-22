# Calm Launcher

**Turn your Android phone into a dumb phone, without giving up the apps you need.**

A home screen with no icons, no colour and no feed. Just the names of the apps you chose, in black and white.

[![Latest release](https://img.shields.io/github/v/release/shihabalratul/calm-dumb-android-launcher?label=download&color=black)](https://github.com/shihabalratul/calm-dumb-android-launcher/releases/latest)
![Android 10 or later](https://img.shields.io/badge/Android-10%2B-black)
[![Licence: GPL v3](https://img.shields.io/badge/licence-GPLv3-black)](LICENSE)

<p>
  <img src="docs/screenshots/home-dark.png" width="32%" alt="Home screen in white on black: clock, weather, today's screen time, a greyscale calendar widget and four app names">
  <img src="docs/screenshots/home-light.png" width="32%" alt="The same home screen in black on white">
  <img src="docs/screenshots/apps.png" width="32%" alt="Searching the list of all apps by name">
</p>

## Why

Bright icons and badges are designed to be tapped. Take them away and picking up your phone becomes a decision again: you open the app you came for, then put the phone down.

## What it does

- **A list, not a grid.** Your chosen apps by name on home. Everything else is one swipe and a few letters away.
- **Only black and white.** White on black, or black on white.
- **Widgets that keep quiet.** Any app's widget, shown in greyscale, with its buttons still working. Resize them, or stack several in one place and swipe between them.
- **Clock and weather** in one small widget. Tap the weather for the full forecast.
- **Screen time** from your phone's own Digital Wellbeing, as a greyscale widget that's there from the start, with no extra permission. Or as plain text under the clock, and per app.
- **Updates itself** from this page, and asks you first.

## Private by design

- No accounts, ads, analytics or trackers.
- No third-party libraries. The whole app is under 200 KB.
- Your screen time never leaves your phone.
- It goes online for only two things: the weather for a city you type in, and checking this page for updates.

## Install

1. Download the `.apk` from the [latest release](https://github.com/shihabalratul/calm-dumb-android-launcher/releases/latest) on your phone, open it, and allow the install.
2. Open Calm Launcher and tap **Set as home screen**. In Android's question, choose **Calm Launcher**, then **Set as default**. Leave "Don't ask again" unticked, because it keeps your old launcher.
3. Press and hold any name in **All apps** to put it on home.

To go back, choose your old launcher under Android's default home app setting.

This is an early version, tested on an Android 16 emulator. If something is off on your phone, please [open an issue](https://github.com/shihabalratul/calm-dumb-android-launcher/issues) with the model and Android version.

## Using it

| To | Do this |
|---|---|
| See every app | Swipe up, or tap **All apps** |
| Add an app to home, or move it up | Press and hold its name |
| Add a widget, or open settings | Press and hold an empty spot on home |
| Move, resize or remove a widget | Press and hold it |
| See the full forecast | Tap the weather. It opens [Yr](https://www.yr.no/en) in your browser |

## Permissions

| Permission | Why |
|---|---|
| Internet | Weather from Open-Meteo.com, and update checks on GitHub. |
| Usage access | Only for showing screen time as text. The figures stay on the phone. The Digital Wellbeing widget doesn't need it. |
| Install apps | Installing this app's own updates. Android asks you each time. |

The last two are off until you turn them on.

**Usage access greyed out?** Android does this for apps from outside an app store. Use the Digital Wellbeing widget instead, or tap the switch once, open the app's info page, tap the three dots, then **Allow restricted settings**. Some phones don't offer that.

## Planned

Daily time limits and app locks. They were in 0.1.0, but the permission they relied on made Google Play Protect block the download in some countries. They'll be back once there's a way to do them without it.

## Contributing

Bug reports, ideas and pull requests are welcome. One rule for new features: they should make the phone quieter, not busier.

## Building

Needs JDK 21 and the Android SDK.

```bash
./gradlew testDebugUnitTest assembleRelease
```

## Releasing an update

Installed copies only accept updates signed with the key they were signed with, so keep one key for good and back it up. If it's lost, nobody can update without reinstalling. Never commit it.

1. Once, create the key outside this folder:

   ```bash
   keytool -genkeypair -keystore ~/calm-launcher.keystore -alias calm -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Once, create `keystore.properties` in this folder. Git ignores it.

   ```
   storeFile=/home/you/calm-launcher.keystore
   storePassword=...
   keyAlias=calm
   ```

3. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, then build.
4. Create a GitHub release tagged with the version, such as `v0.2.0`, and attach `app/build/outputs/apk/release/app-release.apk`.

Phones find it within a day, or at once with **Check for updates**.

## Licence

[GPL version 3](LICENSE). Weather data by [Open-Meteo.com](https://open-meteo.com/).
