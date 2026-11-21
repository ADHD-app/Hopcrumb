#!/usr/bin/env bash
# Plan §13.2 / §3.3. Fails when:
#  1. :androidApp releaseRuntimeClasspath contains a denied library (analytics, crash, ads, remote config, …);
#  2. the release APK's permissions differ from androidApp/permissions-allowlist.txt;
#  3. the merged manifest declares USE_EXACT_ALARM, or a foregroundServiceType on anything but Play's asset-pack
#     extraction service (Play AI packs);
#  4. any Swift file or entitlement in iosApp mentions PrivateCloudCompute.
# Usage: scripts/check-privacy.sh [path/to/release.apk]   (builds :androidApp:assembleRelease when no APK is given)
set -euo pipefail
source "$(dirname "$0")/lib-android-sdk.sh"
ROOT="$(repo_root)"; cd "$ROOT"
fail=0

# 1. Deny list (plan §3.3)
DENY=(
  # Any Firebase artifact except the four infrastructure jars that com.google.mlkit:common pulls in (S0 finding,
  # accepted with the Nano tier under OD-3; see docs/spikes/RESULTS.md). Firebase products stay denied.
  'com\.google\.firebase:(?!firebase-(components|encoders|encoders-json|annotations):)'
  'com\.google\.android\.gms:play-services-measurement'
  'com\.google\.android\.gms:play-services-analytics'
  'com\.google\.android\.gms:play-services-ads'
  'com\.crashlytics'
  'io\.sentry:'
  'com\.revenuecat'
  'com\.appsflyer'
  'com\.adjust\.sdk'
  'com\.applovin'
  'com\.facebook\.android:audience-network'
  'com\.unity3d\.ads'
  'com\.ironsource'
  'com\.launchdarkly'
  'io\.split\.client'
  'com\.optimizely'
  'com\.google\.mlkit:genai-speech-recognition'
  'com\.google\.mlkit:genai-agent'
)
echo "== Dependency deny list (releaseRuntimeClasspath)"
deps="$(./gradlew -q :androidApp:dependencies --configuration releaseRuntimeClasspath)"
for pattern in "${DENY[@]}"; do
  hits="$(PATTERN="$pattern" perl -ne 'print if /$ENV{PATTERN}/' <<<"$deps" | sort -u)"
  if [[ -n "$hits" ]]; then
    echo "DENIED dependency matching '$pattern':"; echo "$hits"; fail=1
  fi
done

# 2 + 3. Release APK permissions and manifest
APK="${1:-}"
if [[ -z "$APK" ]]; then
  ./gradlew -q :androidApp:assembleRelease
  APK="$(ls androidApp/build/outputs/apk/release/*.apk | head -1)"
fi
AAPT2="$(build_tool aapt2)"
echo "== Permissions in $APK"
actual="$("$AAPT2" dump permissions "$APK" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p" | sort -u)"
expected="$(grep -vE '^\s*(#|$)' androidApp/permissions-allowlist.txt | sort -u)"
if [[ "$actual" != "$expected" ]]; then
  echo "Permissions differ from androidApp/permissions-allowlist.txt (< allow-list, > APK):"
  diff <(echo "$expected") <(echo "$actual") || true
  fail=1
else
  echo "OK: $(wc -l <<<"$actual" | tr -d ' ') permissions match the allow-list"
fi
manifest="$("$AAPT2" dump xmltree --file AndroidManifest.xml "$APK")"
if grep -q android.permission.USE_EXACT_ALARM <<<"$manifest"; then echo "FORBIDDEN in merged manifest: USE_EXACT_ALARM"; fail=1; fi
# A foregroundServiceType is allowed only on Play's asset-pack extraction service (merged from asset-delivery for Play
# AI packs, owner decision 2026-11-21). Any other component with one fails (D-23).
ALLOWED_FGS='com.google.android.play.core.assetpacks.ExtractionForegroundService'
fgs_owners="$(awk '/E: (service|activity|receiver|provider)/{name=""} /android:name\(/{if(name=="" && match($0,/"[^"]*"/)) name=substr($0,RSTART+1,RLENGTH-2)} /android:foregroundServiceType\(/{print name}' <<<"$manifest" | sort -u)"
while read -r owner; do
  [[ -z "$owner" || "$owner" == "$ALLOWED_FGS" ]] && continue
  echo "FORBIDDEN in merged manifest: foregroundServiceType on $owner"; fail=1
done <<<"$fgs_owners"

# 4. iOS: no Private Cloud Compute
echo "== iOS Private Cloud Compute"
if grep -rIl --include='*.swift' --include='*.entitlements' --include='*.plist' 'PrivateCloudCompute' iosApp 2>/dev/null; then
  echo "FORBIDDEN: PrivateCloudCompute referenced in iosApp"; fail=1
fi

if [[ $fail -ne 0 ]]; then echo "check-privacy: FAILED"; exit 1; fi
echo "check-privacy: OK"
