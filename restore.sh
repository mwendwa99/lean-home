#!/usr/bin/env bash
# The emergency way back, from a computer: ./restore.sh [TV-IP]
# Turns the apps on Lean Home's list back on and gives the home screen back to Google TV. Normally you don't need it:
# choose Original in Lean Home. Use it if Lean Home was uninstalled first, or doesn't open.
set -euo pipefail
cd "$(dirname "$0")"

PKG=io.github.mwendwa99.leanhome
HOME_ACTIVITY=com.google.android.apps.tv.launcherx/.home.HomeActivity
SAFETY=app/src/io/github/mwendwa99/leanhome/Safety.java
LIST="$(sed -n '/DEBLOAT = {/,/^    };/p' "$SAFETY" | sed 's#//.*##' | grep -oE '"[A-Za-z0-9_.]+"' | tr -d '"')"
[ -n "$LIST" ] || { echo "Couldn't read the list of apps from $SAFETY."; exit 1; }
. scripts/tv.sh

DREAM="$(SH settings get secure screensaver_default_component | cut -d/ -f1)"
OFF="$(SH pm list packages -d | sed -n 's/^package://p')"
FAILED=0
for p in com.google.android.apps.tv.launcherx com.google.android.tungsten.setupwraith $DREAM $LIST; do
  printf '%s\n' "$OFF" | grep -qxF "$p" || continue
  if SH pm enable "$p" | grep -q 'new state: enabled'; then
    echo "On again: $p"
  else
    echo "Couldn't turn on: $p"; FAILED=1
  fi
done
SH settings delete secure screensaver_components >/dev/null
if SH cmd package set-home-activity "$HOME_ACTIVITY" | grep -q Success; then
  echo "Home screen: Google TV."
else
  echo "Couldn't set Google TV's home screen."; FAILED=1
fi
if [ -n "$(SH pm path $PKG || true)" ]; then
  echo
  echo "Lean Home is still installed, and if it's in Lean Home mode it switches again after a restart. Choose Original"
  echo "in it, or uninstall it now: adb -s $TARGET uninstall $PKG"
fi
[ "$FAILED" = 0 ] || { echo "Some steps failed (see above)."; exit 1; }
echo "Done. Restart the TV."
