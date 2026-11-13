#!/usr/bin/env bash
# Plan §13.2 / 0.1 item 14. 16 KB page-size check for an APK or AAB:
#  - zipalign -c -P 16 -v 4 (uncompressed .so files 16 KB aligned in the zip);
#  - every arm64-v8a and x86_64 .so has every PT_LOAD segment aligned to 2**14 or more.
# Usage: scripts/check-16kb.sh <app.apk|app.aab>   (an AAB needs `bundletool` on PATH or BUNDLETOOL_JAR)
set -euo pipefail
source "$(dirname "$0")/lib-android-sdk.sh"
INPUT="${1:?usage: check-16kb.sh <apk-or-aab>}"
WORK="$(mktemp -d)"; trap 'rm -rf "$WORK"' EXIT

APK="$INPUT"
if [[ "$INPUT" == *.aab ]]; then
  if [[ -n "${BUNDLETOOL_JAR:-}" ]]; then BT=(java -jar "$BUNDLETOOL_JAR"); else BT=(bundletool); fi
  "${BT[@]}" build-apks --bundle="$INPUT" --output="$WORK/app.apks" --mode=universal
  unzip -q -o "$WORK/app.apks" universal.apk -d "$WORK"
  APK="$WORK/universal.apk"
fi

fail=0
echo "== zipalign -c -P 16 $APK"
if ! "$(build_tool zipalign)" -c -P 16 -v 4 "$APK" > "$WORK/zipalign.txt"; then
  grep -v "(OK" "$WORK/zipalign.txt" | tail -20; fail=1
else
  echo "OK"
fi

echo "== ELF PT_LOAD alignment"
OBJDUMP="$(llvm_objdump)"
unzip -q -o "$APK" 'lib/arm64-v8a/*' 'lib/x86_64/*' -d "$WORK/x" 2>/dev/null || true
count=0
while IFS= read -r so; do
  count=$((count + 1))
  bad="$("$OBJDUMP" -p "$so" | awk '/LOAD/ { for (i = 1; i <= NF; i++) if ($i == "align") { split($(i+1), p, "\\*\\*"); if (p[2] + 0 < 14) print $(i+1) } }')"
  if [[ -n "$bad" ]]; then echo "NOT 16 KB aligned: ${so#"$WORK/x/"} ($bad)"; fail=1; fi
done < <(find "$WORK/x" -name '*.so' 2>/dev/null)
echo "checked $count .so files"

if [[ $fail -ne 0 ]]; then echo "check-16kb: FAILED"; exit 1; fi
echo "check-16kb: OK"
