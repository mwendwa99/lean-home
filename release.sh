#!/usr/bin/env bash
# For the maintainer: makes dist/LeanHome.apk for a GitHub release, without anyone's TMDB key.
# Your own LeanHome.apk has your key inside (from config.properties): never publish that one.
set -euo pipefail
cd "$(dirname "$0")"

[ -f leanhome.keystore ] || { echo "leanhome.keystore is missing: a release must be signed with the same key as the last."; exit 1; }
VERSION="$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' app/AndroidManifest.xml)"
grep -qF "## $VERSION" CHANGELOG.md || { echo "CHANGELOG.md has no entry for $VERSION."; exit 1; }
[ -z "$(git status --porcelain)" ] || echo "Warning: uncommitted changes are in this build."

. scripts/jdk.sh
./test.sh
rm -rf dist && mkdir -p dist
LEANHOME_CONFIG=config.example.properties LEANHOME_OUT=dist/LeanHome.apk ./build.sh
rm -f dist/*.idsig

# The release must hold no key: the generated one is empty, and yours isn't anywhere in the app.
stop() { rm -rf dist; echo "STOP: $1. dist/ is deleted."; exit 1; }
grep -q 'TMDB_KEY = "";' out/gen/io/github/mwendwa99/leanhome/Config.java || stop "the build has a TMDB key"
if [ -f config.properties ]; then
  KEY="$(sed -n 's/^[[:space:]]*tmdb_key[[:space:]]*=[[:space:]]*//p' config.properties | tail -1 | tr -d '\r" ')"
  # The APK unpacked: compressed files can't be searched.
  mkdir -p out/check && (cd out/check && "$JAVA_HOME/bin/jar" xf ../../dist/LeanHome.apk)
  if [ -n "$KEY" ] && printf '%s\n' "$KEY" | grep -rqaFf - out/check; then stop "your TMDB key is in the build"; fi
fi
if command -v sha256sum >/dev/null 2>&1; then (cd dist && sha256sum LeanHome.apk > SHA256SUMS)
else (cd dist && shasum -a 256 LeanHome.apk > SHA256SUMS); fi
echo
echo "Ready: dist/LeanHome.apk and dist/SHA256SUMS, no key inside. To publish:"
echo "  gh release create v$VERSION dist/LeanHome.apk dist/SHA256SUMS --title \"Lean Home $VERSION\" --generate-notes"
