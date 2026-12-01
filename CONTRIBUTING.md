# Contributing

Bug reports, reports from other TCL models, and pull requests are welcome. For a bigger change, open an issue first.

## Build and test

Needs a JDK 17+ and the Android SDK (build-tools and one platform; Android Studio brings all of it). On Windows, use Git
Bash. The scripts find the tools, or set `JAVA_HOME` and `ANDROID_HOME`.

```bash
./test.sh      # unit tests on the computer: "All tests passed"
./build.sh     # "Built LeanHome.apk"; makes your own signing key the first time
./install.sh   # installs your build on your TV
```

There is no emulator setup: what the window manager, remote and TCL's firmware do can only be checked on a TV. Say in the
pull request which model and Android version you tried, or that you didn't.

## How the code is laid out

Package `io.github.mwendwa99.leanhome`, minSdk 30, targetSdk 33, Java 8 language level, no libraries.

- **`Safety`**: what the switch turns off, and what it must never touch.
- **`HomeMode`, `ModeJob`, `Adb`**: the switch, over the TV's own ADB. Main process, with the artwork (`ShelfJob`),
  weather (`WeatherJob`) and screensaver (Android 11 crashes a screensaver in any other process).
- **`HomeActivity`, `HomeView`, `Shelf`, `Catalog`**: the home screen, in the `:home` process, which never goes online.
- **`Watchdog`**: back to Google TV's home screen after 3 crashes in 5 minutes.
- **`RemoteKeys`, `RemoteMap`**: the remote's buttons. To find a button's number: `adb shell getevent -lq`, then press it.
- Pure-Java logic (no Android imports) is listed in `test.sh`'s `PURE` and has unit tests in `tests/`.

## Rules

- **Safe first.** Turn apps off only through the switch (`pm disable-user --user 0`), so *Original* can bring them back.
  Never uninstall system apps or clear their data. Never turn off an app that saved a Wi-Fi network (`wifiOwners`) or
  anything in `Safety.PROTECTED`. A change to `Safety` needs a test and a reason.
- **Keep the way back working**: *Original*, the watchdog and `restore.sh`.
- **60 frames per second**: no allocations in `onDraw`, no disk or network on the UI thread, one or two full-screen
  layers per frame, and draw only while something moves.
- **Keep `setTranslucent(false)`** in `HomeActivity.onCreate`. Without it Android 11 leaves the last app stacked above
  Home, and Home goes black.
- **No secrets**: never commit `config.properties`, `*.keystore` or `*.apk`, and never log a key. Remove addresses, Wi-Fi
  names and account names from logs and screenshots.
- New online services go in [PRIVACY.md](PRIVACY.md).

By contributing you agree that your work is under the [MIT license](LICENSE).

## Making a release (maintainer)

1. Raise `versionCode` and `versionName` in `app/AndroidManifest.xml`, and add the version to `CHANGELOG.md`.
2. Run `./release.sh`: it tests, builds without a TMDB key, checks that none got in, and writes `dist/`.
3. Publish `dist/LeanHome.apk` and `dist/SHA256SUMS` with the command it prints. Never upload the `LeanHome.apk` in the
   project's main folder: it holds your own key.

Back up `leanhome.keystore` somewhere private. Without it, people can't update. To use a password of your own for a new
key, set `LEANHOME_KS_PASS`.
