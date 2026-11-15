#!/usr/bin/env bash
# Plan §13.4: creates the Play upload key (once, by the owner) and the git-ignored keystore.properties that
# androidApp/build.gradle.kts reads, so `./gradlew :androidApp:bundleRelease` produces a signed AAB.
#
# Usage: scripts/make-upload-key.sh [keystore path]     (default: ~/.hopcrumb/hopcrumb-upload.jks, outside the repo)
#
# With Play App Signing, Google keeps the app-signing key and this is only the upload key: if it is lost, Play
# support can reset it. Still back up the .jks file and the password (a password manager), and never commit either.
# CI later gets it as secrets: UPLOAD_KEYSTORE_B64 (base64 of the .jks), UPLOAD_KEYSTORE_PASSWORD, UPLOAD_KEY_ALIAS,
# UPLOAD_KEY_PASSWORD; the workflow decodes the file and sets UPLOAD_KEYSTORE_PATH.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
STORE="${1:-$HOME/.hopcrumb/hopcrumb-upload.jks}"
ALIAS="upload"
PROPS="$ROOT/keystore.properties"

if [[ -e "$STORE" ]]; then echo "$STORE already exists; not overwriting it." >&2; exit 1; fi
if [[ -e "$PROPS" ]]; then echo "$PROPS already exists; move it away first." >&2; exit 1; fi
command -v keytool >/dev/null || { echo "keytool not found (it comes with the JDK)." >&2; exit 1; }

read -r -s -p "Password for the upload key (at least 6 characters): " PASS; echo
read -r -s -p "Same password again: " PASS2; echo
[[ "$PASS" == "$PASS2" ]] || { echo "The passwords differ." >&2; exit 1; }
[[ ${#PASS} -ge 6 ]] || { echo "Too short." >&2; exit 1; }
read -r -p "Name or organisation on the certificate (e.g. Hopcrumb): " CN
CN="${CN:-Hopcrumb}"

mkdir -p "$(dirname "$STORE")"
# PKCS12 uses one password for the store and the key. 25+ years: Play requires validity past 2033.
STOREPASS="$PASS" keytool -genkeypair -v -storetype PKCS12 -keystore "$STORE" -alias "$ALIAS" \
  -keyalg RSA -keysize 4096 -validity 10000 -storepass:env STOREPASS -dname "CN=$CN"
chmod 600 "$STORE"

umask 077
cat > "$PROPS" <<EOF
# Play upload key for release builds (scripts/make-upload-key.sh). Git-ignored; never commit it.
storeFile=$STORE
storePassword=$PASS
keyAlias=$ALIAS
keyPassword=$PASS
EOF

echo
echo "Created $STORE and $PROPS."
echo "Back up the .jks file and the password now. Signed builds: ./gradlew :androidApp:bundleRelease"
echo "For CI later: base64 -i \"$STORE\" | pbcopy   # paste as the UPLOAD_KEYSTORE_B64 secret"
