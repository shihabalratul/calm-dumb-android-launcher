# Calm Launcher

**Turn your Android phone into a dumb phone, without giving up the apps you need.**

A home screen with no icons, no colour and no feed. Just the names of the apps you chose, in black and white.

[![Latest release](https://img.shields.io/github/v/release/shihabalratul/calm-dumb-android-launcher?label=download&color=black)](https://github.com/shihabalratul/calm-dumb-android-launcher/releases/latest)
![Android 10 or later](https://img.shields.io/badge/Android-10%2B-black)
[![Licence: GPL v3](https://img.shields.io/badge/licence-GPLv3-black)](LICENSE)

<p>
  <img src="docs/screenshots/home-dark.png" width="24%" alt="Home screen in white on black: clock, weather, today's screen time, a greyscale calendar widget and four app names">
  <img src="docs/screenshots/home-light.png" width="24%" alt="The same home screen in black on white">
  <img src="docs/screenshots/apps.png" width="24%" alt="Searching the list of all apps by name">
  <img src="docs/screenshots/limit.png" width="24%" alt="Setting a daily limit or a lock for one app">
</p>

## Why

Bright icons and badges are designed to be tapped. Take them away and picking up your phone becomes a decision again: you open the app you came for, then put the phone down.

## What it does

- **A list, not a grid.** Your chosen apps by name on home. Everything else is one swipe and a few letters away.
- **Only black and white.** White on black, or black on white.
- **Widgets that keep quiet.** Any app's widget, shown in greyscale, with its buttons still working. Resize them, or stack several in one place and swipe between them.
- **Clock and weather** in one small widget. Tap the weather for the full forecast.
- **Screen time** in plain sight, and per app.
- **Time limits that hold.** When an app's time is up you get 5 more minutes, once. Then it's closed until tomorrow. Raising a limit only takes effect the next day.
- **Locks** for apps you'd rather not open at all. Calls always work: the Phone app can't be locked.
- **Updates itself** from this page, and asks you first.

## Private by design

- No accounts, ads, analytics or trackers.
- No third-party libraries. The whole app is about 160 KB.
- Your screen time never leaves your phone.
- It goes online for only two things: the weather for a city you type in, and checking this page for updates.

## Install

1. Download the `.apk` from the [latest release](https://github.com/shihabalratul/calm-dumb-android-launcher/releases/latest) on your phone, open it, and allow the install.
2. Open Calm Launcher, then **All apps** > **Launcher settings** > **Use as home screen**.
3. Press and hold any name in **All apps** to put it on home.

To go back, choose your old launcher under Android's default home app setting.

This is an early version, tested on an Android 16 emulator. If something is off on your phone, please [open an issue](https://github.com/shihabalratul/calm-dumb-android-launcher/issues) with the model and Android version.

## Using it

| To | Do this |
|---|---|
| See every app | Swipe up, or tap **All apps** |
| Add, limit or lock an app | Press and hold its name |
| Add a widget | Press and hold an empty spot |
| Move, resize or remove a widget | Press and hold it |
| See the full forecast | Tap the weather. It opens [Yr](https://www.yr.no/en) in your browser |

## Permissions

| Permission | Why |
|---|---|
| Internet | Weather from Open-Meteo.com, and update checks on GitHub. |
| Usage access | Screen time and time limits. The figures stay on the phone. |
| Accessibility | Noticing when a limited or locked app is opened. It gets app names only and can't read the screen. |
| Install apps | Installing this app's own updates. Android asks you each time. |

The last three are off until you turn them on. A lock is there to help you stop, not to stop someone determined: you can always switch the permission off.

**Android says a setting is restricted?** Android 13 and later does this for apps from outside the Play Store. Open the app's info page, tap the three dots, then **Allow restricted settings**.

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
