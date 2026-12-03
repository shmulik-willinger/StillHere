#!/usr/bin/env bash
# Creates the private key that signs StillHere releases, once. Every later release must be signed with
# the same key, or Android refuses to install it as an update. Keep a backup of both files it writes.
set -euo pipefail
dir="${STILLHERE_RELEASE_DIR:-$HOME/.stillhere}"
store="$dir/stillhere-release.jks"
props="$dir/release.properties"
java=${JAVA_HOME:+$JAVA_HOME/bin/}

if [[ -f "$store" || -f "$props" ]]; then
  printf 'A release key already exists in %s. Refusing to overwrite it.\n' "$dir" >&2
  exit 1
fi
mkdir -p "$dir"
chmod 700 "$dir"
password="$(openssl rand -base64 48 | tr -dc 'A-Za-z0-9' | cut -c1-32)"
"${java}keytool" -genkeypair -keystore "$store" -storetype PKCS12 -storepass "$password" \
  -alias stillhere -keyalg RSA -keysize 4096 -validity 10000 \
  -dname "CN=${STILLHERE_SIGNER:-StillHere}, O=StillHere" >/dev/null
umask 077
cat > "$props" <<EOF
storeFile=$store
storePassword=$password
keyAlias=stillhere
keyPassword=$password
EOF
chmod 600 "$store" "$props"
printf 'Release key created:\n  %s\n  %s\nBack up both files somewhere safe, such as a password manager.\n' "$store" "$props"
