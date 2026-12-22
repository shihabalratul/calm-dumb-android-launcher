# Calm Launcher

An Android home screen without icons or colour, made to be looked at less.

- **Home** is a list of the app names you choose. All other apps are in a searchable list.
- **Black on white or white on black.** Nothing else.
- **Widgets** from any app, shown in greyscale. Resize them, or put several in one place and swipe between them.
- **Clock and weather** in one small widget, there from the start and removable.
- **Screen time** for today, and per app.
- **Limits and locks.** When an app's time is up you can have 5 more minutes, once. Then it's closed until tomorrow.

Android 10 or later. No accounts, ads, analytics or third-party libraries.

## Using it

- Swipe up, or tap **All apps**, for every app.
- Press and hold a name to put it on home, limit it or lock it.
- Tap the weather for a detailed forecast on [Yr](https://www.yr.no/en), in your browser.
- Press and hold a widget to move, resize or remove it. Press and hold an empty spot to add one.

## Permissions

| Permission | Why |
|---|---|
| Internet | Weather from Open-Meteo.com, and update checks on GitHub. |
| Usage access | Screen time and time limits. The figures stay on the phone. |
| Accessibility | Noticing when a limited or locked app is opened. It gets app names only and can't read the screen. |
| Install apps | Installing this app's own updates. Android asks you each time. |

The last three are off until you turn them on. A lock is there to help you stop, not to stop someone determined: you can always switch the permission off.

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
