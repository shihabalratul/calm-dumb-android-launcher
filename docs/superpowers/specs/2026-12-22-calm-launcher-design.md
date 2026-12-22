# Calm launcher: design

Reference for look and behaviour: `mockup/launcher-demo.html`.

> **0.2.0:** limits and locks are postponed, and the accessibility permission is gone with them, because Google Play
> Protect blocks downloads that ask for it in some countries. The parts below about limits, locks and the accessibility
> service describe 0.1.0 (tag `v0.1.0`). To try next: the launcher, as home app, checking which app is in front through
> usage access while the screen is on. That needs testing on real phones.

> **0.2.2:** launcher settings open only by pressing and holding an empty spot on home, and the app list is just search and
> names. Screen time always comes from the phone, never from a count of our own: either Digital Wellbeing's widget, which
> needs no usage access, or text under the clock through usage access. The widget is added once, when the launcher first
> becomes the home screen, if the phone has it. Android asks the user to confirm. It can be removed and doesn't come back.

## Why

A launcher for the owner's own Android phone that removes distraction: no icons, no colour, and help with cutting screen time.

**It fails if** it starts pulling attention itself, for example with badges, suggestions, colour or notifications.

## What was asked for

**Home**
- Bookmarked apps as a plain list of names, with no icons.
- Widgets live on home. There is no separate widget page.
- White on black or black on white, chosen in settings.

**App drawer**
- Every app as a name in a searchable list.

**Clock and weather widget**
- Built in, on home by default after install, and removable like any other widget.
- Clock on the left. Weather on the right with a simple sun or cloud symbol.
- Tapping the weather opens a detailed forecast in the browser (Yr.no, by position rounded to about 1 km).
- Compact, two rows: time and weather, then date and today's screen time (when that is on).

**Layout**
- Balanced and tidy: widgets at the top, everything on one left edge, app list low on the screen within thumb reach.

**Other apps' widgets**
- Add any widget that another app provides.
- When adding one, choose its own space or the same place as an existing widget. Sharing is offered even when there is free space, and is the only choice when there isn't.
- Widgets that share a place are switched by swiping left or right.
- Resizable when the provider allows it.
- Whatever the provider supports should work: buttons, scrolling lists, live updates and the provider's own setup screen.
- Shown in greyscale, with an option to show the original.

**Screen time, limits and locks** (each off until turned on in settings)
- Today's screen time as one line of text. Tapping it shows time per app.
- Daily time limit per app. When it runs out: a 30 second wait, then 5 more minutes, once. After that the app is closed until tomorrow.
- Lock an app completely. Turning a lock off takes effect the next day.

**Updates and security** (asked for during the build)
- Over-the-air updates from the project's GitHub releases.
- Open source on GitHub, with care taken over security.

## Calls made by the builder

- **Updates** are looked for once a day, which can be turned off. A download is refused unless it is this app, newer, and signed with the same key. Android asks before installing.
- **Used time is also noted by the launcher** for limited apps, because Android can forget recent use after a forced restart.

- **Raising or removing a limit starts the next day.** Otherwise it would get around "once, then done". Lowering a limit is immediate. Turning the whole feature off also waits until the next day if any limit or lock is set.
- **Weather** comes from Open-Meteo, which is free and needs no account or key. The city is typed in once, so no location permission is needed. Only that place is sent.
- **The Phone app, Android Settings and the launcher can't be locked or limited**, so an emergency call is never blocked.
- **A day** starts at local midnight.
- **Widget colours:** greyscale, and inverted only when the widget's own brightness clashes with the theme. Android widgets often follow the system's dark mode, so inverting every one would be wrong.
- **Long press** opens the options for an app name or a widget.
- **Android 10 or later.**

## Approaches

1. **Native Kotlin with standard Android views (picked).** Android's widget hosting is built on these views, so provider features, touch and resizing work directly. Small app, quick to start.
2. **Native Kotlin with Jetpack Compose.** Less code for lists and settings, but widgets have to be wrapped, which makes swiping against a widget's own scrolling harder.
3. **Flutter or React Native.** Widget hosting, usage data and app blocking would all be native code anyway.

The user handed over how it is built, so 1 is the builder's pick.

## How the parts work

| Part | How |
|---|---|
| Being the home app | Activity with the `HOME` category. The user picks it as the default launcher. |
| App list | `LauncherApps`, updated when apps are installed or removed. |
| Widgets | `AppWidgetHost`, with the provider's setup and resize rules respected. |
| Swiping | The shared space takes over only clearly sideways drags. Taps and vertical scrolling go to the widget. |
| Greyscale | A colour filter applied while drawing the widget. |
| Screen time | `UsageStatsManager`. The user grants Usage access. |
| Limits and locks | An accessibility service sees which app is in front, including apps opened from notifications or recents, and shows the block screen. It does not read screen content. |
| Storage | On the phone only. No accounts and no analytics. |

## Licence

GPL version 3. Code: `github.com/shihabalratul/calm-dumb-android-launcher`.

## Known limits

- A widget's layout, fonts and built-in icons can't be changed.
- The owner can always switch off the accessibility permission, so a lock slows them down but can't force them.
- Setting the phone's date forward ends the day early, and with it any limit.
- Because the app isn't from the Play Store, Android 13 and later may require "Allow restricted settings" in the app's info screen before the accessibility service can be turned on.

## Not included

Icons, notification badges, app suggestions, gestures beyond those above, tablets, Play Store release.
