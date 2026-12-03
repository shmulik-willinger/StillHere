#!/usr/bin/env bash
# Builds a personal test APK with installed Android SDK tools and no Maven downloads.
set -euo pipefail
project="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
version="${STILLHERE_BUILD_TOOLS:-36.0.0}"
tools="$sdk/build-tools/$version"
android="$sdk/platforms/android-36/android.jar"
output="$project/build/local-debug"
java=${JAVA_HOME:+$JAVA_HOME/bin/}

for dependency in "$android" "$tools/aapt2" "$tools/d8" "$tools/zipalign" "$tools/apksigner"; do
  if [[ ! -f "$dependency" ]]; then
    printf 'Missing %s. Install Android SDK Platform 36 and Build-Tools %s.\n' "$dependency" "$version" >&2
    exit 1
  fi
done

if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
mkdir -p "$output"/{classes,dex,generated}
find "$output/classes" "$output/dex" "$output/generated" -type f -delete

# The version lives in app/build.gradle so Gradle and both scripts always agree.
name="$(sed -n "s/^ *versionName '\(.*\)'.*/\1/p" "$project/app/build.gradle" | head -1)"
code="$(sed -n "s/^ *versionCode \([0-9]*\).*/\1/p" "$project/app/build.gradle" | head -1)"

main="$project/app/src/main"
"$tools/aapt2" compile --dir "$main/res" -o "$output/resources.zip"
sed 's/<manifest /<manifest package="com.stillhere.archive" /' "$main/AndroidManifest.xml" > "$output/AndroidManifest.xml"
"$tools/aapt2" link -I "$android" --manifest "$output/AndroidManifest.xml" \
  --rename-manifest-package com.stillhere.archive --java "$output/generated" \
  --min-sdk-version 29 --target-sdk-version 36 --version-code "$code" --version-name "$name" \
  --debug-mode -o "$output/resources.apk" "$output/resources.zip"
find "$main/java" "$output/generated" -name '*.java' -print0 |
  xargs -0 "${java}javac" -encoding UTF-8 --release 17 -cp "$android" -d "$output/classes"
find "$output/classes" -name '*.class' -print0 |
  xargs -0 "$tools/d8" --debug --min-api 29 --lib "$android" --output "$output/dex"
cp "$output/resources.apk" "$output/with-dex.apk"
(cd "$output/dex" && zip -q -j "$output/with-dex.apk" ./*.dex)
"$tools/zipalign" -f 4 "$output/with-dex.apk" "$output/aligned.apk"

default_key="$HOME/.android/debug.keystore"
if [[ ! -f "$default_key" ]]; then default_key="$output/debug.keystore"; fi
key="${STILLHERE_DEBUG_KEYSTORE:-$default_key}"
if [[ ! -f "$key" ]]; then
  "${java}keytool" -genkeypair -keystore "$key" -storepass android -keypass android \
    -alias androiddebugkey -dname 'CN=Android Debug,O=Android,C=US' -keyalg RSA \
    -keysize 2048 -validity 10000
fi
"$tools/apksigner" sign --ks "$key" --ks-pass pass:android --key-pass pass:android \
  --ks-key-alias androiddebugkey --out "$output/StillHere.apk" "$output/aligned.apk"
"$tools/apksigner" verify "$output/StillHere.apk"
printf '%s\n' "$output/StillHere.apk"
