<div align="center">

<img src="docs/images/banner.svg" alt="Frost Launcher: a frosted glass home screen for Android TV" width="100%">

<p>
  <a href="https://github.com/legogit007/frost-launcher/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/legogit007/frost-launcher/actions/workflows/ci.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/license-Apache%202.0-blue.svg"></a>
  <img alt="Android 7.0+" src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84.svg">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.5-7F52FF.svg">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4.svg">
  <a href="CONTRIBUTING.md"><img alt="PRs welcome" src="https://img.shields.io/badge/PRs-welcome-brightgreen.svg"></a>
</p>

**A home screen for Android TV and Google TV.**<br>
The shows you're watching fill the top of the screen, your apps sit on a frosted glass dock below,
and Quick Settings is one press of the Home button away.

[Features](#features) · [Get started](#get-started) · [Download](#download) · [Build](#building) ·
[Privacy](#privacy) · [Contributing](#contributing) · [License](#license)

</div>

<br>

<p align="center">
  <img src="docs/images/home-illustration.svg" alt="Illustration of the Frost home screen: a featured show at the top and a row of app tiles on a frosted glass dock" width="90%">
  <br>
  <sub>Illustration with made-up content.</sub>
</p>

## Highlights

- **Continue watching, front and centre.** Your shows fill the Featured row, in a new order each
  day, and move on to the next one every 10 seconds.
- **A frosted glass dock.** Real blur and refraction on Android 12 and 13, with focus lift, sway
  and idle dimming.
- **Quick Settings on the Home button.** Hold Home for Power Off, Wi‑Fi, Audio, Sleep Timer,
  Bluetooth and the whole of Settings, over any app.
- **Recent apps.** Press Home twice to jump back to an app, or force stop it.
- **Private by default.** No accounts, analytics, ads or servers. Online extras are off until you
  turn them on, and use your own TMDB key.
- **Small and fast.** Baseline Profiles, a release APK under 3 MB, and a manual DI container with no
  annotation processing.

## Features

| Area           | What it does                                                                                                                                                                                                                                                                                                                   |
| -------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Home           | Featured row (Continue watching in a new order each day, then 4 series and movies trending on TMDB today with your own TMDB key, moving on to the next show every 10 seconds; or a wallpaper), app grid on a glass dock, focus lift and sway, idle dimming; Back returns to the top                                            |
| Apps           | Edit Home Screen (move apps with the remote), Hide App, Open in Play Store (apps Play installed, to check for updates), Delete App                                                                                                                                                                                             |
| Recent apps    | Press Home twice: apps opened since the TV started, newest next to the home screen; Select returns to one, Up opens its App info page to force stop it, Back returns to the app you were in                                                                                                                                    |
| Quick Settings | Hold Home: Power Off, Wi‑Fi/Ethernet, Audio, Sleep Timer, Bluetooth, Accessibility, Settings, Search, Google Home; a Frost Settings tab with all of Settings in place                                                                                                                                                          |
| Settings       | Apps per row (4–6), order (yours or A–Z), app names, hidden apps; glass frosting, wallpapers (or your photo), reduce motion; clock, 12/24‑hour, profile picture; Continue watching, change shows automatically, recommendations (optionally opened in Nuvio); Home button; open Frost after restart; backup, restore and reset |

Settings is a tab in Quick Settings (the gear), and also opens full screen from its tile on the
home screen, from the device's app list, and from the gear on the launcher's page in Android's
app settings. Over other apps, Quick Settings is an overlay that can't show pickers or permission
prompts, so those steps continue in the full-screen Settings.

## Get started

1. Download `FrostLauncher-<version>.apk` from the
   [latest release](https://github.com/legogit007/frost-launcher/releases/latest) and install it
   on your TV (see [Download](#download)), or build it yourself (see [Building](#building)).
2. Open **Frost** from the TV's app list.
3. Turn on the **Frost Home button** service when Frost asks (Settings › Home Screen › Home
   button). The remote's Home button now opens Frost.
4. Optional: in Settings › Show Details, turn on online details and add your own
   [TMDB API key](https://www.themoviedb.org/settings/api) for summaries and recommendations.

## Download

Signed APKs are on the [Releases](https://github.com/legogit007/frost-launcher/releases) page.
Releases are immutable: once published, their files and tags can't be changed. To check a download
with the [GitHub CLI](https://cli.github.com/):

```bash
gh release verify-asset v1.0.4 FrostLauncher-1.0.4.apk --repo legogit007/frost-launcher
```

Every official APK is signed with the same key. Its SHA-256 certificate fingerprint is:

```text
5f9c9ed74e787b8449de7a58193a0a68ec615f5cd0f28e7afb8ab67e002e2748
```

Compare it with `apksigner verify --print-certs FrostLauncher-1.0.4.apk` (Android SDK
build-tools), or with an app such as [AppVerifier](https://github.com/soupslurpr/AppVerifier)
using the package name `app.frostlauncher`. An APK with a different fingerprint isn't ours, and
Android won't install it as an update.

## Requirements

Android 7.0 (API 24) or later: Android TV, Google TV, and Fire TV on Fire OS 6 (API 25) or later.

| Feature                                   | Needs                                                                                                                                 |
| ----------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| Glass blur                                | Android 12; earlier versions draw glass as a solid dark material                                                                      |
| Glass refraction                          | Android 13                                                                                                                            |
| Continue watching                         | Android 8 and the system's TV provider (Watch Next); elsewhere Settings shows it as not available                                     |
| Power Off, Sleep Timer                    | Android 9 for standby; on Android 7 and 8 Power Off opens the system's power menu and the Sleep Timer can't put the TV to sleep       |
| Crash details for native crashes and ANRs | Android 11                                                                                                                            |
| Backups in Download                       | Android 10                                                                                                                            |
| Bluetooth, Google Home, Search            | Google TV's pairing screen and Google Home panel where the TV has them; otherwise the TV's Bluetooth settings, and no Google Home tab |
| Open in Play Store                        | Google Play; on Fire TV, Open in Appstore (Amazon Appstore)                                                                           |

Fire OS keeps the remote's Home key for its own launcher, so the Home button service never sees
it there: press twice and hold (recent apps, Quick Settings) don't work, and only "Open Frost
after restart" can bring Frost forward when Amazon's home screen opens.

## Building

You need Android Studio (its bundled JDK is used) and the Android SDK with platform 37.2.

```bash
./gradlew :app:assembleDebug
```

Release builds (an APK, or the App Bundle for Google Play):

```bash
./gradlew :app:assembleRelease
```

```bash
./gradlew :app:bundleRelease
```

Release signing reads `keystore.properties` in the project root, which is ignored by git:

```properties
storeFile=upload-keystore.jks
storePassword=…
keyAlias=upload
keyPassword=…
```

Without it, release builds are signed with the debug key, for local testing only.

Install on a TV with wireless debugging on (find its address with `adb mdns services`):

```bash
adb connect <tv-address>:<port>
```

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Making Frost the home screen

Turn on the "Frost Home button" accessibility service from the launcher's own prompt
(Settings › Home Screen › Home button). The remote's Home button then opens Frost, and, with
"Open Frost after restart" (on by default), Frost opens whenever the TV shows its own home screen,
which some TVs start at boot whatever launcher is picked. Where Android sends Home to the TV's
own launcher, Frost opens as an ordinary task rather than as Home, so the TV launcher keeps
handling the remote's app buttons.

For development, the same can be done over adb:

```bash
adb shell cmd package set-home-activity --user 0 app.frostlauncher/.MainActivity
```

```bash
adb shell settings put secure enabled_accessibility_services app.frostlauncher/app.frostlauncher.system.HomeButtonService
```

```bash
adb shell settings put secure accessibility_enabled 1
```

If other accessibility services are already on, append ours (colon-separated) instead of
replacing the list. Force-stopping the app turns the service off; `adb install -r` keeps it.

<details>
<summary><b>Project layout</b></summary>

```text
app/src/main/kotlin/app/frostlauncher/
├── MainActivity.kt, FrostApplication.kt, AppContainer.kt, FrostTheme.kt   app wiring (manual DI)
├── LauncherApp.kt         root composable: home screen + Quick Settings and recent apps over it
├── core/crash/            on-device crash reports, shown at the next launch
├── core/designsystem/     tokens (points→dp, grid metrics, type, color, motion), glass surfaces, icons
├── core/network/          Coil's image downloads over the platform HTTP client
├── data/apps/             installed apps, artwork, launching, app order, recent apps, store pages
├── data/recommendations/  today's trending series and movies from TMDB, cached for the day
├── data/settings/         settings model and storage, backups, picked photos
├── data/showdetails/      optional show details from TVmaze and TMDB
├── data/system/           network status, system actions, sleep timer, Home button status
├── data/watchnext/        Continue watching (TvProvider Watch Next) and artwork URLs
├── feature/appswitcher/   the recent-apps switcher (press Home twice)
├── feature/home/          HomeViewModel, HomeScreen, Featured row, AppTile, AppMenu, clock
├── feature/homebutton/    the Home button disclosure
├── feature/quicksettings/ QuickSettingsViewModel, QuickSettings, QuickSettingsCoordinator
├── feature/settings/      SettingsActivity, SettingsViewModel, SettingsScreen
└── system/                HomeButtonService (accessibility), AccessibilityOverlay
baselineprofile/           Baseline Profile generator and startup benchmark
```

Sizes are written in design points on a 1920×1080 canvas (`80.pt`) and converted once: Android
TV's 960×540 dp canvas is half of it.

</details>

## Development

| Check           | Command                                                                                                    |
| --------------- | ---------------------------------------------------------------------------------------------------------- |
| Unit tests      | `./gradlew :app:testDebugUnitTest`                                                                         |
| Android Lint    | `./gradlew :app:lintDebug`                                                                                 |
| Kotlin style    | `ktlint` (rules in `.editorconfig`)                                                                        |
| Static analysis | `detekt --config config/detekt/detekt.yml --build-upon-default-config --input app/src,baselineprofile/src` |
| Docs and config | `npx prettier --check "**/*.{md,json,yml,yaml}"`                                                           |
| Secrets         | `gitleaks dir .`                                                                                           |

CI runs all of them on every push and pull request
([.github/workflows/ci.yml](.github/workflows/ci.yml)).

Conventions:

- [Android Kotlin style guide](https://developer.android.com/kotlin/style-guide) (100 columns,
  no wildcard imports), enforced by ktlint's `android_studio` style.
- [Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations):
  UI → ViewModel → repository; one `uiState` `StateFlow` per screen, collected with
  `collectAsStateWithLifecycle`; fakes, not mocks, in tests.
- [Compose API guidelines](https://android.googlesource.com/platform/frameworks/support/+/androidx-main/compose/docs/compose-api-guidelines.md):
  `modifier` is the first optional parameter; state hoisted into state holders; fast-changing
  values read in layout and draw lambdas only.

Baseline Profiles are generated on a TV and committed; see
[docs/BASELINE_PROFILE.md](docs/BASELINE_PROFILE.md).

## Privacy

Frost has no accounts, analytics, ads or servers of its own. Online show details and
recommendations are off until you turn them on, and use your own TMDB key. The full policy is in
[docs/PRIVACY.md](docs/PRIVACY.md).

The optional "Frost Home button" accessibility service only answers the remote's Home button and
notes which app opens; it can't read what's on screen. See the privacy policy for details.

## Contributing

Bug reports, ideas and pull requests are welcome.

- Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.
- Use the [issue templates](https://github.com/legogit007/frost-launcher/issues/new/choose) for
  bugs and feature requests.
- Report security problems privately as described in [SECURITY.md](SECURITY.md).
- Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md).

See [CHANGELOG.md](CHANGELOG.md) for what changed in each release.

## License

Frost Launcher is licensed under the [Apache License 2.0](LICENSE).

Third-party components:

- [Inter](https://rsms.me/inter/) font, SIL Open Font License 1.1 —
  `app/src/main/assets/licenses/inter-ofl.txt`. The four weights in `res/font` are Inter 4.001
  trimmed with fonttools (glyph names and optional OpenType features removed; every character,
  outline and kerning pair kept).
- AndroidX, Jetpack Compose, Kotlin coroutines, Coil, Kyant Backdrop and ZXing, all Apache
  License 2.0 — `app/src/main/assets/licenses/apache-2.0.txt`.
- Show data from [TMDB](https://www.themoviedb.org) and [TVmaze](https://www.tvmaze.com)
  (CC BY-SA), used only with the user's consent. This product uses the TMDB API but is not
  endorsed or certified by TMDB.
- The TMDB logo (`res/drawable/tmdb_logo.xml`), converted unchanged from one of
  [TMDB's approved logos](https://www.themoviedb.org/about/logos-attribution) and shown in
  Settings › Show Details as TMDB's terms require. It is TMDB's mark and isn't covered by this
  project's license.

Android, Android TV, Google TV, Google Play and Google Home are trademarks of Google LLC. Fire TV
is a trademark of Amazon.com, Inc. or its affiliates. Frost Launcher is an independent project
and isn't affiliated with or endorsed by Google, Amazon, TMDB, TVmaze or Nuvio.
