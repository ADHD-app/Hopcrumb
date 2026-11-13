#!/usr/bin/env bash
# Shared helpers: locate the Android SDK and its tools. Sourced by the check scripts.
repo_root() { cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd; }

android_sdk() {
  if [[ -n "${ANDROID_HOME:-}" ]]; then echo "$ANDROID_HOME"; return; fi
  if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then echo "$ANDROID_SDK_ROOT"; return; fi
  local props; props="$(repo_root)/local.properties"
  if [[ -f "$props" ]]; then sed -n 's/^sdk\.dir=//p' "$props"; return; fi
  echo "ANDROID_HOME is not set and local.properties has no sdk.dir" >&2; exit 2
}

# Newest build-tools binary, e.g. build_tool aapt2
build_tool() {
  local sdk; sdk="$(android_sdk)"
  local dir; dir="$(ls -d "$sdk"/build-tools/*/ 2>/dev/null | sort -V | tail -1)"
  [[ -x "$dir/$1" ]] || { echo "$1 not found in $sdk/build-tools" >&2; exit 2; }
  echo "$dir$1"
}

llvm_objdump() {
  local sdk; sdk="$(android_sdk)"
  local bin; bin="$(ls -d "$sdk"/ndk/*/toolchains/llvm/prebuilt/*/bin/llvm-objdump 2>/dev/null | sort -V | tail -1)"
  if [[ -n "$bin" ]]; then echo "$bin"; return; fi
  command -v llvm-objdump || { echo "llvm-objdump not found (install an NDK or LLVM)" >&2; exit 2; }
}
