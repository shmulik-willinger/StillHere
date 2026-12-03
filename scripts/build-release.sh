#!/usr/bin/env bash
# Builds the release APK people install: not debuggable, optimised, and signed with the release key made
# by scripts/create-release-key.sh. Uses installed Android SDK tools only, no Maven downloads.
set -euo pipefail
project="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
version="${STILLHERE_BUILD_TOOLS:-36.0.0}"
tools="$sdk/build-tools/$version"
android="$sdk/platforms/android-36/android.jar"
output="$project/build/release"
props="${STILLHERE_RELEASE_PROPERTIES:-$HOME/.stillhere/release.properties}"
java=${JAVA_HOME:+$JAVA_HOME/bin/}

for dependency in "$android" "$tools/aapt2" "$tools/d8" "$tools/zipalign" "$tools/apksigner"; do
  if [[ ! -f "$dependency" ]]; then
    printf 'Missing %s. Install Android SDK Platform 36 and Build-Tools %s.\n' "$dependency" "$version" >&2
    exit 1
  fi
done
if [[ ! -f "$props" ]]; then
  printf 'No release key found at %s. Run scripts/create-release-key.sh first.\n' "$props" >&2
  exit 1
fi
setting() { sed -n "s/^$1=//p" "$props" | head -1; }
store="$(setting storeFile)"
alias="$(setting keyAlias)"
# The passwords go to apksigner through the environment, never on the command line.
export STILLHERE_STORE_PASS="$(setting storePassword)"
export STILLHERE_KEY_PASS="$(setting keyPassword)"

# The version lives in app/build.gradle so Gradle and this script always agree.
gradle="$project/app/build.gradle"
name="$(sed -n "s/^ *versionName '\(.*\)'.*/\1/p" "$gradle" | head -1)"
code="$(sed -n "s/^ *versionCode \([0-9]*\).*/\1/p" "$gradle" | head -1)"
if [[ -z "$name" || -z "$code" ]]; then
  printf 'Could not read versionName and versionCode from %s.\n' "$gradle" >&2
  exit 1
fi

if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
rm -rf "$output"
mkdir -p "$output"/{classes,dex,generated}

main="$project/app/src/main"
"$tools/aapt2" compile --dir "$main/res" -o "$output/resources.zip"
sed 's/<manifest /<manifest package="com.stillhere.archive" /' "$main/AndroidManifest.xml" > "$output/AndroidManifest.xml"
# No --debug-mode: the app is not debuggable, so other tools can't attach to it or read its private data.
"$tools/aapt2" link -I "$android" --manifest "$output/AndroidManifest.xml" \
  --rename-manifest-package com.stillhere.archive --java "$output/generated" \
  --min-sdk-version 29 --target-sdk-version 36 --version-code "$code" --version-name "$name" \
  -o "$output/resources.apk" "$output/resources.zip"
find "$main/java" "$output/generated" -name '*.java' -print0 |
  xargs -0 "${java}javac" -encoding UTF-8 --release 17 -g:none -cp "$android" -d "$output/classes"
find "$output/classes" -name '*.class' -print0 |
  xargs -0 "$tools/d8" --release --min-api 29 --lib "$android" --output "$output/dex"
cp "$output/resources.apk" "$output/unsigned.apk"
(cd "$output/dex" && zip -q -j "$output/unsigned.apk" ./*.dex)
"$tools/zipalign" -f -p 4 "$output/unsigned.apk" "$output/aligned.apk"

apk="$output/StillHere-$name.apk"
"$tools/apksigner" sign --ks "$store" --ks-key-alias "$alias" \
  --ks-pass env:STILLHERE_STORE_PASS --key-pass env:STILLHERE_KEY_PASS --out "$apk" "$output/aligned.apk"
"$tools/apksigner" verify "$apk"
rm -rf "$output"/{classes,dex,generated} "$output"/*.zip "$output/resources.apk" "$output/unsigned.apk" \
  "$output/aligned.apk" "$output/AndroidManifest.xml" "$apk.idsig"
printf '%s\n' "$apk"
