#!/usr/bin/env bash
# Unit tests for the pure-Java logic (no Android imports), on the computer's JDK.
set -euo pipefail
cd "$(dirname "$0")"

. scripts/jdk.sh
SRC=app/src/io/github/mwendwa99/leanhome
# The app's files with no Android imports.
PURE=(Safety.java Ordering.java Focus.java HomeCache.java Press.java Services.java ShelfIndex.java Latest.java ShelfMath.java Spring.java Slides.java Menus.java RemoteMap.java Accent.java Weather.java Rating.java Top10.java ApkFiles.java ArtKey.java Options.java)

rm -rf out/test && mkdir -p out/test
"$JAVA_HOME/bin/javac" -encoding UTF-8 --release 8 -nowarn -Xlint:-options -d out/test "${PURE[@]/#/$SRC/}" $(find tests -name '*.java')
classes=$(cd tests/io/github/mwendwa99/leanhome && ls *Test.java | sed 's/\.java$//')
"$JAVA_HOME/bin/java" -cp out/test io.github.mwendwa99.leanhome.TestRunner $classes
