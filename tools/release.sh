#!/usr/bin/env bash
# Publishes the current version as a GitHub release so installed apps can update themselves.
#
# Needs: signing/keystore.properties + signing/vimaps-release.jks (the release key), the
# Android SDK, and an authenticated `gh` CLI.
# Usage:  tools/release.sh "What's new in this version"
set -euo pipefail
cd "$(dirname "$0")/.."
REPO="VivekMuralee07/ViMaps"
NOTES="${1:-Bug fixes and improvements.}"

[ -f signing/keystore.properties ] || { echo "Missing signing/keystore.properties (release key)"; exit 1; }
VERSION=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
echo "Building ViMaps $VERSION…"
./gradlew -q :app:assembleRelease

OUT=app/build/outputs/apk/release
DIST=dist/release-$VERSION
rm -rf "$DIST" && mkdir -p "$DIST"
for abi in arm64-v8a armeabi-v7a x86_64 universal; do
  cp "$OUT/app-$abi-release.apk" "$DIST/ViMaps-$VERSION-$abi.apk"
done
# Refuse to publish anything not signed with the release key.
CERT=$(grep -E '^storeFile=' signing/keystore.properties | cut -d= -f2)
APKSIGNER="$(ls -d "$ANDROID_HOME"/build-tools/*/ | sort -V | tail -1)apksigner"
"$APKSIGNER" verify --print-certs "$DIST/ViMaps-$VERSION-arm64-v8a.apk" | grep -q "CN=ViMaps" \
  || { echo "APK isn't signed with the ViMaps release key ($CERT)"; exit 1; }

echo "Creating release v$VERSION…"
ID=$(gh api "repos/$REPO/releases" -f tag_name="v$VERSION" -f target_commitish=main \
      -f name="ViMaps $VERSION" -f body="$NOTES" --jq .id)
for f in "$DIST"/*.apk; do
  echo "Uploading $(basename "$f")…"
  gh api -X POST "https://uploads.github.com/repos/$REPO/releases/$ID/assets?name=$(basename "$f")" \
     -H "Content-Type: application/vnd.android.package-archive" --input "$f" --jq .name >/dev/null
done
echo "Done: https://github.com/$REPO/releases/tag/v$VERSION"
