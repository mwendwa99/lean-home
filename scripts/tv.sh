# Sourced by install.sh and restore.sh: finds adb and the TV, connects, and checks it's a TCL on Android 11 or newer.
# Sets ADB and TARGET, and SH (runs a shell command on the TV).
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
for d in "$SDK" "${LOCALAPPDATA:-}/Android/Sdk" "$HOME/AppData/Local/Android/Sdk" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
  if [ -n "$d" ] && { [ -x "$d/platform-tools/adb" ] || [ -f "$d/platform-tools/adb.exe" ]; }; then ADB="$d/platform-tools/adb"; break; fi
done
[ -n "${ADB:-}" ] || ADB="$(command -v adb || true)"
[ -n "$ADB" ] || { echo "adb not found. Install Android platform-tools (see INSTALL.md)."; exit 1; }

port_open() {
  if command -v timeout >/dev/null 2>&1; then timeout 1 bash -c "exec 3<>/dev/tcp/$1/5555" 2>/dev/null
  else nc -z -G 1 "$1" 5555 >/dev/null 2>&1; fi   # macOS has no timeout
}

TV="${1:-}"
if [ -z "$TV" ]; then
  # This computer's IPv4 addresses on private networks -> their /24 subnets.
  if command -v cygpath >/dev/null 2>&1; then
    MINE="$(ipconfig | tr -d '\r' | grep -E 'IPv4' | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+' || true)"
  else
    MINE="$( (hostname -I 2>/dev/null || ifconfig 2>/dev/null || ip -4 addr) | grep -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+' || true)"
  fi
  NETS="$(printf '%s\n' "$MINE" | grep -E '^(192\.168|10|172\.(1[6-9]|2[0-9]|3[01]))\.' | cut -d. -f1-3 | sort -u || true)"
  [ -n "$NETS" ] || { echo "Couldn't tell this computer's network. Run: $0 <TV-IP>"; exit 1; }
  echo "Looking for TVs on: $(echo $NETS | sed 's/ /.x, /g').x"
  FOUND="$(for n in $NETS; do for i in $(seq 1 254); do
    ( port_open "$n.$i" && echo "$n.$i" || true ) &
  done; done; wait)"
  COUNT="$(printf '%s' "$FOUND" | grep -c . || true)"
  if [ "$COUNT" = 0 ]; then
    echo "No TV found. Check the TV is on, on the same Wi-Fi, with USB debugging on; or run: $0 <TV-IP>"
    exit 1
  elif [ "$COUNT" -gt 1 ]; then
    echo "Found more than one device:"; printf '  %s\n' $FOUND
    echo "Pick one: $0 <TV-IP>"
    exit 1
  fi
  TV="$FOUND"
fi
TARGET="$TV"; [[ "$TARGET" == *:* ]] || TARGET="$TARGET:5555"

# The TV asks "Allow USB debugging?" for this computer the first time.
"$ADB" connect "$TARGET" >/dev/null || true
echo "Connecting to $TARGET. If the TV asks \"Allow USB debugging?\", choose Always allow."
for _ in $(seq 1 60); do
  STATE="$("$ADB" -s "$TARGET" get-state 2>/dev/null | tr -d '\r' || true)"
  [ "$STATE" = device ] && break
  [ "$("$ADB" devices | grep -F "$TARGET" | awk '{print $2}')" = "" ] && "$ADB" connect "$TARGET" >/dev/null 2>&1 || true
  sleep 2
done
[ "${STATE:-}" = device ] || { echo "The TV didn't allow the connection. Try again and choose Always allow."; exit 1; }
SH() { "$ADB" -s "$TARGET" shell "$@" </dev/null | tr -d '\r'; }
MAKER="$(SH getprop ro.product.manufacturer) $(SH getprop ro.product.brand)"
echo "Connected: $(SH getprop ro.product.manufacturer) $(SH getprop ro.product.model), Android $(SH getprop ro.build.version.release)."
if ! printf '%s' "$MAKER" | grep -qi tcl && [ "${LEANHOME_ANY_TV:-}" != 1 ]; then
  echo "This isn't a TCL TV. Lean Home is made and tested for TCL only, so this stops here."
  echo "(To go on anyway, at your own risk: LEANHOME_ANY_TV=1 $0 $TV)"
  exit 1
fi
[ "$(SH getprop ro.build.version.sdk)" -ge 30 ] || { echo "Lean Home needs Android 11 or newer."; exit 1; }
