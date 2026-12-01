# Sourced by build.sh and test.sh: finds a JDK and sets JAVA_HOME.
if [ -z "${JAVA_HOME:-}" ]; then
  for d in "/c/Program Files/Android/Android Studio/jbr" "/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
           "/opt/android-studio/jbr" "$HOME/android-studio/jbr"; do
    if [ -x "$d/bin/javac" ]; then JAVA_HOME="$d"; break; fi
  done
fi
if [ -z "${JAVA_HOME:-}" ] && command -v java >/dev/null 2>&1; then
  JAVA_HOME="$(java -XshowSettings:properties -version 2>&1 | sed -n 's/^ *java\.home = //p' | tr -d '\r')"
  command -v cygpath >/dev/null 2>&1 && JAVA_HOME="$(cygpath -u "$JAVA_HOME")"
fi
[ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ] || { echo "JDK not found. Install JDK 17+ and set JAVA_HOME."; exit 1; }
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
