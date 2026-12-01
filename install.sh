#!/usr/bin/env bash
# Installs (or updates) Lean Home on a TCL Google TV on this network: ./install.sh [TV-IP]
# Uses LeanHome.apk if you built one; else downloads the latest release; else builds it.
# On the TV, once: turn on USB debugging (see INSTALL.md).
set -euo pipefail
cd "$(dirname "$0")"

PKG=io.github.mwendwa99.leanhome
URL=https://github.com/mwendwa99/lean-home/releases/latest/download/LeanHome.apk
. scripts/tv.sh

APK=LeanHome.apk
if [ ! -f "$APK" ]; then
  echo "Downloading the latest release..."
  mkdir -p dist
  if curl -fsSL "$URL" -o dist/LeanHome-download.apk; then APK=dist/LeanHome-download.apk
  else echo "Couldn't download it: building it here."; ./build.sh; fi
fi

if ! "$ADB" -s "$TARGET" install -r "$APK"; then
  echo
  echo "Not installed. If it says INSTALL_FAILED_UPDATE_INCOMPATIBLE, the TV has a Lean Home signed with another key:"
  echo "choose Original in Lean Home on the TV first, then uninstall it, then run this again."
  exit 1
fi
SH "appops set $PKG AUTO_START allow 2>/dev/null || appops set $PKG APP_AUTO_START allow 2>/dev/null" || true
SH am start -n "$PKG/.SettingsActivity" >/dev/null
echo
echo "Installed. Lean Home is open on the TV: choose Lean Home to switch."
echo "The TV asks \"Allow USB debugging?\" once more (this time for Lean Home itself): choose Always allow."
