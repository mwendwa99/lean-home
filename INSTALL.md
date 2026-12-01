# Install Lean Home on a TCL Google TV

About 10 minutes. You need the TV's remote and a computer on the same Wi-Fi. Check first that
[your TV is supported](README.md#does-it-work-on-my-tv), and read [what gets turned off](README.md#what-it-turns-off).

## 1. Prepare the TV (once)

1. Open *Settings → System → About*.
2. Press *Android TV OS build* 7 times, until it says you're a developer.
3. Go back to *Settings → System → Developer options* and turn on *USB debugging*.
4. Note the TV's address: *Settings → Network & Internet* → your Wi-Fi network → *IP address*.

Leave USB debugging on: Lean Home uses it on the TV itself to switch. Only allow computers you know
([why](SECURITY.md#usb-debugging)).

## 2. Get adb on the computer (once)

`adb` is Google's tool for talking to Android devices.

- Windows: `winget install Google.PlatformTools`
- macOS: `brew install android-platform-tools`
- Debian or Ubuntu: `sudo apt install adb`
- Or download it from [Google](https://developer.android.com/tools/releases/platform-tools).

Open a new terminal afterwards.

## 3. Install

**Any computer:** download `LeanHome.apk` from
[the latest release](https://github.com/mwendwa99/lean-home/releases/latest), open a terminal in that folder, and run
these with your TV's address instead of `192.0.2.10`:

```bash
adb connect 192.0.2.10
adb -s 192.0.2.10:5555 install -r LeanHome.apk
```

The TV asks **Allow USB debugging?** Choose **Always allow**, and run the second command again if it failed.

**Or the automatic way** (macOS, Linux, or Git Bash on Windows): it finds the TV, downloads the app and opens it.

```bash
git clone https://github.com/mwendwa99/lean-home.git
cd lean-home
./install.sh                # or: ./install.sh 192.0.2.10
```

To check the download, compare `sha256sum LeanHome.apk` with `SHA256SUMS` on the release page.

## 4. Switch

1. Open **Lean Home** from the TV's apps and choose **Lean Home**.
2. The TV asks **Allow USB debugging?** once more, this time for Lean Home itself. Choose **Always allow**.
3. Wait while it switches.
4. Under *Make it yours*, pick what you like: pictures, movie posters, apps and weather. All of it is optional.

## Update

Install the new version over the old one, the same way as step 3. Your settings and app order stay. Don't choose
anything in Lean Home afterwards: just press **Home**.

If you built your own app with `./build.sh`, `./install.sh` installs that one. Versions signed with different keys can't
replace each other: choose **Original**, uninstall, then install.

## Movie artwork (optional)

The released app has no TMDB key. With your own, streaming apps show popular titles:

1. Make a free account at [themoviedb.org](https://www.themoviedb.org) → *Settings → API* → copy the short *API Key*. The QR
   code in Lean Home's settings opens that page on your phone.
2. On the TV, open the **Lean Home** tile → *Movie posters*. Type the key and your country's two letters, then **Save**.
   The keyboard in the Google TV phone app can paste it.
3. *Messages* on the same screen says when the pictures are ready, or what went wrong.

The key stays on the TV and only goes to TMDB. Building the app yourself? You can put the key in `config.properties`
instead. Then it's inside your `LeanHome.apk`, so don't share that file.

## Screensaver timing (optional)

To start it after 3 minutes: `adb shell settings put system screen_off_timeout 180000`

## Troubleshooting

- **No TV found, or connection refused**: check the TV is on, on the same Wi-Fi, with *USB debugging* on. Give its
  address: `./install.sh 192.0.2.10`. The address can change after a restart.
- **unauthorized**: answer **Always allow** on the TV, then try again.
- **The switch stops with a message about the Wi-Fi**: turning off the app that saved your Wi-Fi would erase the
  network, so Lean Home stops before changing anything. In *Settings → Network & Internet*, forget the network and
  connect again, then retry. Still stopping? An old network out of range may be saved. List them with
  `adb shell cmd wifi list-networks` and remove that one with `adb shell cmd wifi forget-network <id>`. Not the one
  you're using, or the TV drops off the network.
- **No posters**: the first download can fail while the Wi-Fi settles. It tries again within an hour, or right after a
  restart. Posters need a [TMDB key](#movie-artwork-optional).
- **Weather missing**: check it's on in Lean Home's settings. It appears within a minute online, and hides after 3 hours offline.
- **Wrong time**: *Settings → System → Date & time*, turn off *Automatic time zone* and choose yours.
- **INSTALL_FAILED_UPDATE_INCOMPATIBLE**: see [Update](#update).

## Uninstall

1. Open the **Lean Home** tile and choose **Original**. Wait for it to finish.
2. Uninstall Lean Home from the TV's settings, and turn *USB debugging* off.

## Emergency way back

Use this only if Lean Home was uninstalled before choosing *Original*, or doesn't open any more. On a computer with this
project (macOS, Linux, or Git Bash on Windows):

```bash
./restore.sh                # or: ./restore.sh 192.0.2.10
```

It turns the apps on Lean Home's list back on (including any of those you had turned off yourself) and gives the home
screen back to Google TV. Without the project, the essential part is:

```bash
adb shell pm enable com.google.android.apps.tv.launcherx
adb shell pm enable com.google.android.tungsten.setupwraith
adb shell cmd package set-home-activity com.google.android.apps.tv.launcherx/.home.HomeActivity
adb shell settings delete secure screensaver_components
```

then `adb shell pm enable <package>` for each app in the `DEBLOAT` list of
[`Safety.java`](app/src/io/github/mwendwa99/leanhome/Safety.java).
