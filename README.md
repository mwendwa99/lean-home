<p align="center"><img src="docs/banner.png" alt="Lean Home: a fast, quiet home screen for TCL Google TVs" width="100%"></p>

# Lean Home

A fast, quiet home screen for **TCL Google TVs**. Big artwork, smooth motion, your recent apps first, and no
recommendation rows or ads. One switch turns it on and turns off a list of TCL and Google extras that run in the
background. Nothing is uninstalled, and **Original** brings everything back.

[![CI](https://github.com/mwendwa99/lean-home/actions/workflows/ci.yml/badge.svg)](https://github.com/mwendwa99/lean-home/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

**[Install](INSTALL.md)** · [What it turns off](#what-it-turns-off) · [Going back](#going-back) · [Privacy](PRIVACY.md) · [Contribute](CONTRIBUTING.md)

> [!WARNING]
> Lean Home changes your TV's home screen and turns off system apps. Read [What it turns off](#what-it-turns-off) and
> [Going back](#going-back) first. It comes with no warranty.

## Does it work on my TV?

| TV | Works? |
| --- | --- |
| TCL with Google TV, Android 11 | Yes. Used daily on two of these (Realtek chip, 2 GB memory, 1080p) |
| TCL with Google TV, Android 12 or newer | Untested. [Tell us how it goes](https://github.com/mwendwa99/lean-home/issues/new/choose) |
| TCL with Roku TV or Fire TV | No, they don't run Google TV |
| Other brands | No. It's built around TCL's apps and remote, and the installer stops |

No root needed. Your Android version is in *Settings → System → About*. The app is in English only.

## Install

You need the remote, a computer on the same Wi-Fi, and about 10 minutes.

1. On the TV, turn on **USB debugging**: *Settings → System → About* → press *Android TV OS build* 7 times, then
   *Settings → System → Developer options*.
2. On the computer, download `LeanHome.apk` from
   [the latest release](https://github.com/mwendwa99/lean-home/releases/latest) and run (with your TV's address):

   ```bash
   adb connect 192.0.2.10
   adb install -r LeanHome.apk
   ```

3. On the TV, open **Lean Home**, choose **Lean Home**, and answer *Allow USB debugging?* with **Always allow**.

Step by step, including how to get `adb`, the automatic installer and troubleshooting: **[INSTALL.md](INSTALL.md)**.

## What you get

- **Top shelf**: full-screen artwork for the app you're on. With your own free TMDB key, streaming apps (Netflix, Prime
  Video, Disney+, Showmax and more) show popular titles; otherwise each app shows a picture in its own colours.
- **Grid**: 5 columns of big tiles. The first row is what you used last; the rest is in your order.
- **Hold OK on an app** to move it, hide it, uninstall it (only apps you installed) or see its info.
- **Add apps**: puts hidden and phone-style apps on the grid, and installs APK files from Downloads or a USB drive.
- **Remote buttons**: Netflix, YouTube and Prime Video open those apps. Guard opens Spotify if you have it. The gear
  opens TCL's quick settings, Profile opens Settings, and Channel on the home screen opens live TV.
- **Screensaver**: a slideshow of the artwork with the clock, date and weather. It dims from 22:00 to 06:00.
- **Kids only**: the default. Artwork only from titles rated for children, checked one by one. *All ages* adds
  Netflix's weekly Top 10 for your country.
- **Make it yours**: the Lean Home tile has a short setup list: kids only or all ages, movie posters, your apps, and the
  weather (on or off, °C or °F).
- **Light**: on the test TV, the home screen used about 70 MB of memory at rest, and 2.3% of frames were late while
  scrolling for a minute.

<p align="center"><img src="docs/settings.png" alt="Lean Home settings: pictures, and adding movie posters with a QR code" width="80%"></p>

## What it turns off

While Lean Home is on, these are turned off if your TV has them (`pm disable-user`, never uninstalled):

| What | Includes |
| --- | --- |
| Google TV | its home screen (with "Who's watching?" profiles), first-setup recovery screen and screensaver |
| Google apps | Play Games, YouTube Music, feedback, smart connect |
| TCL entertainment | TCL Channel, Channel Plus, **USB media player, photo gallery** |
| TCL phone features | **screen mirroring** (Miracast, MagiConnect), phone-to-TV link |
| TCL extras | messages, account, assistant, button help, store demo, hotel menu, repair guide, manual, logs |
| Android | printing |

Picture, sound, HDMI inputs, live TV, Google Play, Chromecast built-in, AirPlay, voice search, Bluetooth and system
updates are on a protected list and never touched. Both lists are in
[`Safety.java`](app/src/io/github/mwendwa99/leanhome/Safety.java). Some apps you used may be on the first one: check it.

## Going back

- **Normally**: open the **Lean Home** tile and choose **Original**. Every app and Google TV's home screen come back.
- **By itself**: if the home screen crashes 3 times in 5 minutes, it goes back to Google TV's.
- **To uninstall**: choose **Original** first, then uninstall. Uninstalled too early? The apps stay off until you run
  [`./restore.sh`](INSTALL.md#emergency-way-back) from a computer.

## Artwork

The released app has no TMDB key inside, because a key is personal. To get movie artwork, get your own free key and
type it in Lean Home's settings: see [Movie artwork](INSTALL.md#movie-artwork-optional). Everything else works without one.

## Build

```bash
./test.sh     # ends with "All tests passed"
./build.sh    # ends with "Built LeanHome.apk"
```

Plain Java, no Gradle, no libraries. Needs a JDK 17+ and the Android SDK. See [CONTRIBUTING.md](CONTRIBUTING.md).

## Credits and license

[MIT](LICENSE). Parts adapted from [Free My TV](https://github.com/simbasjungles/free-my-tv) (MIT). Typeface:
[Inter](https://github.com/rsms/inter). Weather by [Open-Meteo.com](https://open-meteo.com) (CC BY 4.0). Streaming
availability by JustWatch. This product uses the TMDB API but is not endorsed or certified by TMDB. Details in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Independent project, not affiliated with TCL, Google or any other company named here.
