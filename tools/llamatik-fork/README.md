# Llamatik fork — double-`llama_sampler_accept` patch (research spike, 2026-11-19)

**Status: PATCHED SOURCE, NOT PUBLISHED.** The app's version catalog stays on the plain Maven
Central artifact `com.llamatik:core:2.4.0`. **Do not** point the build at `mavenLocal` for this
fork: the publish never finished (see "Build attempt" below), so no usable artifact exists.

## What is in this directory

- `Llamatik/` — shallow clone of `https://github.com/llamatik/Llamatik.git` at tag **`v2.4.0`**
  (detached HEAD `20b0fd217c589211e6e34c428183eecee203c701`). The three git submodules
  (`llama.cpp` @ `cd959bae…`, `whisper.cpp` @ `d1be6fde…`, `stable-diffusion.cpp` @
  `32d516c0…`) were initialized with `--depth 1` so the native sources can be inspected/built.
  This directory is **git-ignored** (838 MB); it is reproducible with the clone command below plus
  the patch file. The durable artefacts are this README, `llama_embed_double_accept.patch` and the logs.
- `llama_embed_double_accept.patch` — the **exact, minimal diff** applied to the clone.
- `clone.log`, `submodule-init.log`, `publish-attempt.log` — raw command output.

Llamatik is MIT licensed (`Llamatik/LICENSE`), so patching/forking is legally straightforward.
The upstream repo URL moved to `ferranpons/Llamatik`; the clone above uses the historical
`llamatik/Llamatik` URL from the research notes (GitHub redirects it).

## Root cause — VERIFIED from source, not inferred

Two independent facts, both checked in this checkout:

1. `Llamatik/core/src/commonMain/cpp/llama_embed.cpp` calls `llama_sampler_sample(...)`, which
   **already accepts the token internally**, and then calls `llama_sampler_accept(sampler, tok)`
   again. The vendored `llama.cpp/include/llama.h` (lines 1643–1651) documents `sample()` as
   shorthand for `apply` + `accept`, and `llama.cpp/src/llama-sampler.cpp:896` ends with an
   unconditional `llama_sampler_accept(smpl, token)`. With a JSON grammar in the sampler chain the
   grammar consumes each token twice and aborts on the first `{"` with
   `Unexpected empty grammar stack after accepting piece: {"`. Llamatik 2.2.2, 2.3.0 and 2.4.0
   are byte-identical here; upstream llama.cpp issue #29715 was closed "not planned", so a
   version bump cannot fix it.

2. The redundant accepts were at lines **703, 787, 938, 1142, 1297, 1450** of `v2.4.0`'s
   `llama_embed.cpp` (line numbers shift by 6 in v2.2.2/v2.3.0, same six call sites).

## Exact diff applied

Remove **only** those six redundant post-`llama_sampler_sample` lines:

```diff
--- a/core/src/commonMain/cpp/llama_embed.cpp
+++ b/core/src/commonMain/cpp/llama_embed.cpp
@@ -700,7 +700,6 @@
                     std::strcmp(piece, "<turn|>") == 0 || std::strcmp(piece, "<|turn>") == 0) break;
         }
 
-        llama_sampler_accept(sampler, tok);
         out.push_back(tok);
         session_append_generated_token(tok);
 
@@ -784,7 +783,6 @@
         if (g_cancel_requested.load(std::memory_order_relaxed)) break;
         llama_token tok = llama_sampler_sample(sampler, gen_ctx, -1);
         if (tok < 0 || llama_vocab_is_eog(v, tok)) break;
-        llama_sampler_accept(sampler, tok);
         out.push_back(tok);
         session_append_generated_token(tok);
         if (cur_pos >= n_ctx) break;
@@ -935,7 +933,6 @@
 
         llama_token tok = llama_sampler_sample(sampler, gen_ctx, -1);
         if (tok < 0 || llama_vocab_is_eog(v, tok) || tok == llama_vocab_eot(v)) break;
-        llama_sampler_accept(sampler, tok);
 
         if (!emit_tok(tok)) break;
         ++tokens_generated;
@@ -1139,7 +1136,6 @@
         if (g_cancel_requested.load(std::memory_order_relaxed)) break;
         llama_token tok = llama_sampler_sample(sampler, gen_ctx, -1);
         if (tok < 0 || llama_vocab_is_eog(v, tok)) break;
-        llama_sampler_accept(sampler, tok);
         session_append_generated_token(tok);
         if (cur_pos >= n_ctx) break;
         llama_batch step = llama_batch_init(1, 0, 1);
@@ -1294,7 +1290,6 @@
                     std::strcmp(sp, "<turn|>") == 0 || std::strcmp(sp, "<|turn>") == 0) break;
         }
 
-        llama_sampler_accept(sampler, tok);
         out.push_back(tok);
         session_append_generated_token(tok);
         if (cur_pos >= n_ctx) break;
@@ -1447,7 +1442,6 @@
 
         llama_token tok = llama_sampler_sample(sampler, gen_ctx, -1);
         if (tok < 0 || llama_vocab_is_eog(v, tok) || tok == llama_vocab_eot(v)) break;
-        llama_sampler_accept(sampler, tok);
 
         if (!emit_tok(tok)) break;
         ++tokens_generated;
```

No other line changed. **Kept deliberately:** the grammar sampler is still added before sampling
(`llama_sampler_init_grammar` → chain), and the MTP / speculative-decoding accepts at lines 998,
1018, 1033, 1040 and 1052 are untouched — they belong to a different verification loop and are not
duplicates of `sample()`.

## Build attempt — FAILED (time-box exhausted)

Command (7-minute cap, log in `publish-attempt.log`):

```bash
cd tools/llamatik-fork/Llamatik
LLAMATIK_SKIP_NATIVE_BUILD=1 RELEASE_VERSION=2.4.0-hopcrumb-local1 \
./gradlew :core:publishToMavenLocal \
  -Dorg.gradle.jvmargs="-Xmx4g -Xms1g -XX:MaxMetaspaceSize=1g" \
  -Dkotlin.daemon.jvmargs="-Xmx2g -Xms512m" \
  --no-daemon --console=plain
```

Outcome: the process was killed (exit 137) while still in
`> Task :core:buildCMakeRelWithDebInfo[arm64-v8a]`. **No artifacts were written to
`~/.m2/repository/com/llamatik`.** Reasons, all verified locally:

- The fork's `gradle.properties` asks for `-Xms24g -Xmx24g` (this machine has 16 GB); the command
  line overrides above were required just to start Gradle.
- `LLAMATIK_SKIP_NATIVE_BUILD=1` only skips the **desktop** JNI build (see `core/build.gradle.kts:434`);
  Android's `externalNativeBuild` ignores it and still compiles llama.cpp + whisper.cpp +
  stable-diffusion.cpp for every ABI.
- The build docs (`docs.llamatik.com/guides/building-from-source`) only document GPU CMake flags,
  not a native-free publish; there is no supported "publish Kotlin only" path that produces a
  drop-in replacement for the Maven Central artifact.
- The fork also uses the legacy `com.android.library` plugin with AGP 9 (deprecation warning), while
  this app uses `com.android.kotlin.multiplatform.library`.

Generated CMake caches/build dirs were removed afterwards; only sources and logs remain (~838 MB).

## How to finish the fork later (on a machine with more RAM / time)

```bash
cd tools/llamatik-fork/Llamatik
# Option A: full native publish (needs 24 GB heap, NDK 27/28, all submodules — several GB):
RELEASE_VERSION=2.4.0-hopcrumb-local1 \
./gradlew :core:publishToMavenLocal --console=plain

# Option B: build only the Android AAR then place it in mavenLocal by hand, and verify with:
#   ./gradlew :core:assembleRelease -Pllamatik.android.cpuVariants=false
#   ls ~/.m2/repository/com/llamatik/core/2.4.0-hopcrumb-local1/
```

Then, and only then, switch `gradle/libs.versions.toml` from `llamatik = "2.4.0"` to the local
version, add `mavenLocal()` to the app's `dependencyResolutionManagement.repositories`, and run a
real-device grammar test (`generateJsonStream`) to confirm the abort is gone. Until that happens,
`LlamatikEngine` keeps using the unconstrained path and `StructuredOutputGuard` (`:ai:provider-local`)
hardens the output at the app layer.
