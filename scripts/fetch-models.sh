#!/usr/bin/env bash
# Plan §6.8 / D-22: downloads each model file of the manifest from Hugging Face at its pinned commit, checks size and
# SHA-256 against the manifest, and puts it in build/models/v1/ — the folder layout the app expects behind
# hopcrumb.modelBaseUrl (<url>/<fileName>). The app itself never contacts Hugging Face.
#
# Usage: scripts/fetch-models.sh [--aipacks] [primary|small|all]     (default: all)
#   --aipacks also hard-links each verified file into its Play AI pack module (aipack-helper-<role>/src/main/assets/),
#   which a release AAB with hopcrumb.modelDelivery=aipack needs (androidApp's checkAiPackModels fails without them).
#   Upload to the owner's bucket afterwards (the model files and the licence text), e.g. with Cloudflare's wrangler:
#     npx wrangler r2 object put <bucket>/v1/<fileName> --file build/models/v1/<fileName> \
#         --content-type application/octet-stream --cache-control "public, max-age=31536000, immutable" --remote
#   Local device test: scripts/serve-models.py (serves build/models on :8765) + adb reverse tcp:8765 tcp:8765.
#
# Licence duty (plan §6.7, LFM Open License §4(a)): each model repo's LICENSE at the pinned commit must equal the copy
# the app bundles (LICENCE_FILE, shown in About → Licences); that copy goes beside the model files as LICENCE_OUT.
#
# KEEP IN SYNC with ai/provider-local/.../ModelManifest.kt (fileName, sizeBytes, sha256, HuggingFace source).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/models/v1"
LICENCE_FILE="$ROOT/core/designsystem/src/commonMain/composeResources/files/licences/lfm-open-license-v1.0.txt"
LICENCE_OUT="LFM-Open-License-v1.0.txt"
mkdir -p "$OUT"

#     role     fileName                            sizeBytes   sha256                                                            repo                                 commit
MODELS=(
  "primary LFM2.5-1.2B-Instruct-Q4_K_M.gguf 730895168 b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5 LiquidAI/LFM2.5-1.2B-Instruct-GGUF 8ed288026e23958ad9dfa92d53ed773a8eee7125"
  "small   LFM2.5-350M-Q4_K_M.gguf          229312224 7e6f72643caafc9a68256686638c4d7916f2cec76d1df478d4c3ddcd95a6aed4 LiquidAI/LFM2.5-350M-GGUF          657e078c94084481950a2d555a941481f715536b"
)
aipacks=0
if [[ "${1:-}" == "--aipacks" ]]; then aipacks=1; shift; fi
want="${1:-all}"

place_in_pack() { # role file
  [[ $aipacks -eq 1 ]] || return 0
  local dir="$ROOT/aipack-helper-$1/src/main/assets"
  mkdir -p "$dir"
  ln -f "$OUT/$2" "$dir/$2" 2>/dev/null || cp -f "$OUT/$2" "$dir/$2"
  echo "pack  $2 -> aipack-helper-$1"
}

sha256_of() { shasum -a 256 "$1" | awk '{print $1}'; }
size_of() { stat -f%z "$1" 2>/dev/null || stat -c%s "$1"; }

for row in "${MODELS[@]}"; do
  read -r role file size sha repo commit <<<"$row"
  [[ "$want" == all || "$want" == "$role" ]] || continue
  if ! curl -fsSL --retry 3 "https://huggingface.co/$repo/raw/$commit/LICENSE" | cmp -s - "$LICENCE_FILE"; then
    echo "FAIL  $repo@${commit:0:8}: LICENSE differs from the bundled copy ($LICENCE_FILE); update the app's copy" >&2
    exit 1
  fi
  dest="$OUT/$file"
  if [[ -f "$dest" && "$(size_of "$dest")" == "$size" && "$(sha256_of "$dest")" == "$sha" ]]; then
    echo "ok    $file (already verified)"; place_in_pack "$role" "$file"; continue
  fi
  echo "fetch $file from $repo@${commit:0:8}"
  curl -fL --retry 3 -C - -o "$dest.part" "https://huggingface.co/$repo/resolve/$commit/$file"
  got_size="$(size_of "$dest.part")"; got_sha="$(sha256_of "$dest.part")"
  if [[ "$got_size" != "$size" || "$got_sha" != "$sha" ]]; then
    echo "FAIL  $file: size $got_size (want $size), sha256 $got_sha (want $sha)" >&2
    rm -f "$dest.part"; exit 1
  fi
  mv "$dest.part" "$dest"
  echo "ok    $file ($size bytes, sha256 verified)"
  place_in_pack "$role" "$file"
done
cp "$LICENCE_FILE" "$OUT/$LICENCE_OUT"
echo "ok    $LICENCE_OUT (matches each repo's LICENSE)"
echo "Files in $OUT — serve or upload this folder as <bucket>/v1/."
