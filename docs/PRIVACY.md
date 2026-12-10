# Frost Launcher privacy policy

_Last updated: 10 December 2026._

Frost Launcher ("Frost", "the app") is a home screen for Android TV and Google TV devices. This
policy explains what the app accesses and why. In short: **Frost doesn't collect, store on a
server or sell any personal data.** It has no accounts, no analytics, no advertising and no
servers of its own. The only thing it can share is the names of shows you're watching, and only
if you turn on "Look up details online" (see below). Recommendations, which need your own
TMDB key, send TMDB nothing about you but that key and your language.

## What the app accesses, and why

| What                                                                                                        | Why                                                                                        | Where it goes                                                                                                                                              |
| ----------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------- |
| The list of installed TV apps                                                                               | To show them on the home screen and open them                                              | Stays on the device                                                                                                                                        |
| Continue watching (Android's Watch Next list), only if you allow "Continue watching permission"             | To show what you're watching in the Featured row                                           | Stays on the device                                                                                                                                        |
| Artwork images that other apps publish for Continue watching                                                | To display them                                                                            | Downloaded directly from the address the other app published; Frost sends nothing else with the request                                                    |
| Network connection type (Wi‑Fi, Ethernet, offline)                                                          | Shown in Quick Settings                                                                    | Stays on the device                                                                                                                                        |
| Photos you pick for the wallpaper or profile picture                                                        | To show them                                                                               | Copied into the app's private storage on the device; never uploaded                                                                                        |
| Your settings and app order                                                                                 | To remember your choices                                                                   | Stored on the device; included in Android's own device backup if your device uses it; included in backup files you create yourself in the Downloads folder |
| Names and IDs of what you're watching, only if you turn on "Look up details online"                         | To show a summary, genre, age rating and cast for them                                     | Sent to TVmaze, and to TMDB if you add a TMDB API key (see below). The answers are kept in the app's cache on the device for up to 7 days                  |
| A TMDB API key, only if you enter one                                                                       | To use TMDB for show details and recommendations                                           | Stored on the device only; never included in backups or backup files                                                                                       |
| Today's trending series and movies, only with Recommendations on and a TMDB key entered                     | To show 4 of them after Continue watching                                                  | Asked of TMDB once a day with your key and your device's language; kept in the app's cache on the device for that day                                      |
| A recommendation's TMDB ID, only when you turn on "Open recommendations in Nuvio" and choose Watch in Nuvio | So Nuvio, an app on your TV, opens that title's page                                       | Passed to Nuvio on the device; Frost sends nothing over the network for it                                                                                 |
| A crash report (error details, app version, device model and Android version), only after Frost crashes     | Shown on screen at the next launch, as text and a QR code, so you can choose to pass it on | Stored on the device only until you close it; never sent anywhere and never included in backups                                                            |

## Show details online (optional, off by default)

Settings › Show Details › "Look up details online" is off until you turn it on. When it's on,
for each show in Continue watching that its app identifies (by name, or by an IMDb or TMDB ID the
app includes), Frost asks:

- **TVmaze** (tvmaze.com), which needs no account, and
- **TMDB** (themoviedb.org), only if you entered your own TMDB API key.

Each request contains the show's name or ID, the season and episode number, and your device's
language and country (for the right language and age rating). It doesn't contain anything else
about you, your account or your device. Those services' own privacy policies apply to what they
receive. Turning the setting off stops all such requests. Removing the key, or "Reset all
settings", deletes the key from the device.

## Recommendations (needs your own TMDB key)

Settings › Home Screen › Recommendations shows 4 series and movies trending on TMDB today after
your shows in the Featured row. It does nothing until you enter your own TMDB API key (Settings ›
Show Details), and nothing while Continue watching is off. Once a day, Frost asks TMDB
(themoviedb.org) for today's trending list and for each pick's title image. Each request contains
only your key and your device's language: nothing about what you watch, your account or your
device. The images are downloaded from TMDB's image server. The day's list is kept in the app's
cache on the device and replaced the next day. Selecting a recommendation opens your TV's own
search for its title; Frost sends nothing for that. Turning Recommendations off, or removing the
key, stops all such requests.

## Accessibility service

Frost includes an optional Android accessibility service, "Frost Home button". It is off until
you turn it on, and Frost explains it first and asks for your agreement. When on, it:

- opens Frost when you press the remote's Home button,
- shows the apps you've opened when you press Home twice, so you can go back to one or close it,
- opens Quick Settings when you hold Home,
- opens Frost when the TV shows its own home screen, such as after a restart (Settings › Home
  Screen › Open Frost after restart; on unless you turn it off),
- puts the TV to sleep when you choose Power Off or a Sleep Timer ends.

The service receives Home button presses and a notice each time an app's window opens, which
names only the app (and, for the TV's own home screen, which of its screens opened). From these
it keeps a list of up to ten apps you opened since the TV started, in memory only, for the
recent apps list; it is gone when the TV restarts or the service stops. The same notices show
when the TV's own home screen opens, for "Open Frost after restart". It is configured so that it
can't read what's on screen, and it doesn't see what you type. Nothing it handles is saved or
sent anywhere. You can turn it off any time in Android Settings › Accessibility.

Closing an app from the recent apps list opens Android's own App info page for it, where you
press Force stop yourself; Frost can't stop apps on its own.

## Permissions

- **Internet** — to download Continue watching artwork, and, only if you turn them on, to look up
  show details and to get recommendations.
- **Read TV listings** — only if you allow it, to read Continue watching.
- **Bluetooth connect** — only when you use Quick Settings' Bluetooth button, because the TV's
  accessory pairing screen requires it. Frost makes no Bluetooth connections itself.
- **Request delete packages** — so "Delete App" can open Android's own uninstall confirmation.
- **Network state** — to show Wi‑Fi or Ethernet in Quick Settings.

## Children

Frost is not directed at children and collects no data from anyone.

## Changes

If this policy changes, the new version will be published at the same address with a new date.

## Contact

Questions about this policy: open an issue at
<https://github.com/legogit007/frost-launcher/issues>. To report a security problem privately,
see [SECURITY.md](../SECURITY.md).
