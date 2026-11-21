# Spike results

Plan: `ADHD-app-KMP-plan.md` §9 Phase 0. One section per spike.

## S0 · Toolchain bootstrap (2026-11-13)

**Result: PASS.** All pins of plan §3.1/§3.2 resolve and work together. No "On FAIL" fallback was needed
(KSP 2.3.12, Room 3.0.3, AGP 9.3.3, Xcode 26.6, and D-26 JVM-variant consumption all work).

Identity (plan §0.5, OD-8 final): base package / namespaces `app.hopcrumb.*`, applicationId `app.hopcrumb`
(debug `app.hopcrumb.debug`), iOS bundle id `app.hopcrumb`, display name `Hopcrumb`, database `hopcrumb.db`,
Gradle properties `hopcrumb.*`, convention plugins `hopcrumb.*`, `rootProject.name = "hopcrumb"`, framework `Shared`.
The skeleton was first built as `com.example.steps` and renamed in one pass; every check below was re-run after the rename.

Host: macOS arm64, 16 GB RAM, JDK Zulu 17.0.15, Xcode 26.6 (17F113, iOS 26.5 simulator runtime), Gradle 9.7.0 wrapper.

### Version pins (checked against maven-metadata.xml on Maven Central, Google Maven and the Gradle Plugin Portal)

Every pinned version in `gradle/libs.versions.toml` exists, including the plugin markers (`androidx.room3`,
`com.google.devtools.ksp`, `org.jetbrains.compose`, `com.android.kotlin.multiplatform.library`, …) and the
Llamatik platform artifacts (`core-android`, `core-iosarm64`, `core-iossimulatorarm64`, `core-jvm`).

Entries that were UNVERIFIED, now resolved to the latest stable release:

| Catalog entry | Value | Note |
|---|---|---|
| `activity-compose` (`androidx.activity:activity-compose`) | **1.13.0** | 1.14.0 is alpha |
| `androidx-core` (`androidx.core:core-ktx`) | **1.19.1** | |
| `play-review` (`com.google.android.play:review-ktx`) | **2.0.2** | in the catalog, not used yet |
| `robolectric` (`org.robolectric:robolectric`) | **4.17** | 4.18 is beta |
| `junit4` (`junit:junit`) | **4.13.2** | |
| `room3-testing` artifact name | **`androidx.room3:room3-testing:3.0.3`** | the name is confirmed |
| `androidx.sqlite` that Room 3.0.3 resolves | **2.7.1** | matches the pin (`sqlite`, `sqlite-async`, `sqlite-bundled`) |

Additions to the catalog (needed by the skeleton, at the existing pins): `compose-ui-tooling`,
`compose-ui-tooling-preview` (CMP 1.12.2), `koin-bom` (4.2.2), the four build-logic `*-gradlePlugin` coordinates,
and `[plugins]` aliases for the four convention plugins.

Newer versions exist but were **not** adopted, as the plan requires: Kotlin 2.5.0-RC, AGP 9.5.1, KSP 2.3.13,
CMP 1.13.0-beta02, Navigation 3 1.2.0 (the pin stays 1.2.0-rc01), Koin 4.3.0-Beta1, Room 3.1.0-alpha03.

### Toolchain facts (plan §14.1)

| # | Item | Result |
|---|---|---|
| 1 | KSP 2.3.12 with Kotlin 2.4.21 | **Works.** Room code generation runs on all four targets |
| 2 | Xcode 26.6 with Kotlin 2.4.21 | **Works** (simulator). Building and linking the static framework, then building, installing and launching on an iPhone 17 / iOS 26.5 simulator all succeed. Real device I1 not tested (no device here) |
| 5 | Pure `jvm` + iOS module consumed by Android-KMP modules (D-26) | **Works.** `:core:domain`, `:core:common`, `:ai:core` have no Android target; `:data`, `:feature`, `:shared`, `:ai:provider-mlkit` and `:androidApp` consume their JVM variant |
| 6 | Android-KMP task and KSP configuration names | See the tables below |
| 7 | `androidx.sqlite` version; `room3-testing` name | 2.7.1; `androidx.room3:room3-testing` |
| 8 | `kotlin.time.Clock` / `Instant` without opt-in | **Works** (`SystemClock` in `:platform` uses `kotlin.time.Clock.System.now()` with no `@OptIn`) |
| 9 | Compose coordinates | Catalog coordinates (`org.jetbrains.compose.*:1.12.2`, material3 `1.12.0-alpha03`) resolve and work; the `compose.*` accessors are not used. Compose resources (strings) load on Android and in the iOS simulator Debug build (the `compose-resources` folder is copied into the .app). Release-build check is still open |
| — | compileSdk 37 | Installed as `platforms;android-37.0` (the SDK names it `android-37.0`); `compileSdk = 37` resolves to it with no extra DSL |
| — | Build tools | AGP 9.3.3 installed `build-tools;36.0.0` on its own (its default). `37.0.0` is installed for the scripts |

### Gradle task names (confirmed with `./gradlew :data:tasks --all`)

| Purpose | Task |
|---|---|
| Host tests, pure modules (`:core:domain`, `:core:common`, `:ai:core`, `:core:testing`) | `:<module>:jvmTest` |
| Host tests, `:data` (extra `jvm()` target; DAO tests live in `jvmTest`) | `:data:jvmTest` |
| Android host (unit) tests, Android-KMP modules (`:data`, `:platform`, `:feature`, `:shared`, `:core:designsystem`, `:ai:provider-local`) | `:<module>:testAndroidHostTest` (also `testAndroid` = all variants) |
| Android device tests, Compose modules (`withDeviceTest`) | `:<module>:connectedAndroidDeviceTest` |
| iOS simulator tests | `:<module>:iosSimulatorArm64Test` |
| All targets of a module | `:<module>:allTests` |
| Compile checks | `compileAndroidMain`, `compileKotlinJvm`, `compileKotlinIosSimulatorArm64`, `compileKotlinIosArm64`, `compileAndroidHostTest` |
| iOS framework | `:shared:linkDebugFrameworkIosSimulatorArm64`, `:shared:linkReleaseFrameworkIosArm64`, Xcode: `:shared:embedAndSignAppleFrameworkForXcode` |
| Pure Android modules (`:ai:provider-mlkit`, `:androidApp`) | `testDebugUnitTest`, `assembleDebug`, `lintDebug` |
| `:tools:eval-report` (kotlin-jvm) | `test`, `run` |

Source sets with the Android-KMP plugin: `androidMain`, `androidHostTest`, `androidDeviceTest`.

### KSP configuration names (Android-KMP plugin + `jvm()` + iOS)

`kspAndroid`, `kspJvm`, `kspIosArm64`, `kspIosSimulatorArm64` (and `kspCommonMainMetadata`, not used).
Generated tasks: `kspAndroidMain`, `kspKotlinJvm`, `kspKotlinIosArm64`, `kspKotlinIosSimulatorArm64`,
plus `kspAndroidHostTest`, `kspTestKotlinJvm`, `kspTestKotlinIos*`.
Room writes `AppDatabaseConstructor` actuals under `data/build/generated/ksp/{android,jvm,iosArm64,iosSimulatorArm64}`.

### Room 3 shape (confirmed)

- Package `androidx.room3.*`. Gradle plugin id `androidx.room3`, extension `room3 { schemaDirectory("$projectDir/schemas") }`.
- `@Database(...) @ConstructedBy(AppDatabaseConstructor::class) abstract class AppDatabase : RoomDatabase()` plus
  `expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> { override fun initialize(): AppDatabase }`
  (needs `-Xexpect-actual-classes`).
- Builders: Android `Room.databaseBuilder<AppDatabase>(context, path)`; iOS/JVM `Room.databaseBuilder<AppDatabase>(name = path)`;
  tests `Room.inMemoryDatabaseBuilder<AppDatabase>()`. Then `.setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(io).build()`.
- The schema is exported to `data/schemas/app.hopcrumb.data.db.AppDatabase/1.json` (task `copyRoomSchemas`).

### Other findings

1. **Llamatik 2.2.2** resolves and links on Android and on the iOS simulator. No extra linker flags were needed in
   Xcode: the llama.cpp symbols are in `iosApp.debug.dylib` once `LlamatikEngine` references `LlamaBridge`. The
   release APK holds **54 `.so` files for 4 ABIs, about 215 MB uncompressed**, nearly all from Llamatik, including
   `libwhisper`, `libparakeet` and stable-diffusion code. The plan's "22.4 MB arm64" number needs ABI filters, and possibly excluding the unused
   whisper/SD libraries; S1 must re-measure. All `.so` files pass `check-16kb.sh` (every PT_LOAD is `2**14`, and
   zipalign `-P 16` passes).
2. **ML Kit `genai-prompt` merges these permissions**: `INTERNET`, `ACCESS_NETWORK_STATE`,
   `com.google.android.apps.aicore.service.BIND_SERVICE`. androidx.core adds
   `app.hopcrumb.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`. They are recorded in
   `androidApp/permissions-allowlist.txt`. With `-Phopcrumb.includeNano=false` only the androidx.core permission is left.
3. **Conflict with plan §3.3, "Firebase (any artifact)".** `com.google.mlkit:common:18.11.0`, which genai-prompt pulls
   in, brings `firebase-components`, `firebase-encoders`, `firebase-encoders-json`, `firebase-annotations` and
   `com.google.android.datatransport:*`. This is ML Kit's telemetry plumbing, which OD-3 accepted. `check-privacy.sh`
   allows exactly those four Firebase infrastructure artifacts, and every other `com.google.firebase:*` artifact is
   still denied. **Orchestrator/owner: please confirm.** The alternative is `hopcrumb.includeNano=false`.
4. D-31 switches checked: `-Phopcrumb.includeNano=false -Phopcrumb.localTierEnabled=false` builds the APK with no
   `libllama*`/`libwhisper*` and no ML Kit permissions, compiles `:shared` for iOS with `src/localOff`, and
   `checkModuleRules` shows `:ai:provider-mlkit` and `:ai:provider-local` gone from the graph.
5. `gradle.properties` comments must sit on their own line. The plan's `hopcrumb.includeNano=true   # OD-3 switch`
   would make the value `true   # OD-3 switch`.
6. A generic `iOS Simulator` destination builds x86_64 too, and there is no `iosX64` target. Fix:
   `EXCLUDED_ARCHS[sdk=iphonesimulator*] = x86_64` in `iosApp/project.yml`.
7. The Xcode project is generated by **xcodegen** from `iosApp/project.yml`; both files are committed. The Run Script
   phase exports `JAVA_HOME` from `/usr/libexec/java_home -v 17` when it is unset.
8. Not done in S0: comparing against the kmp.jetbrains.com wizard output (step 1), running on real devices (I1 and an
   API 36 phone), and checking Compose resources in a release static-framework build.

### PASS evidence (2026-11-13)

| Command | Result |
|---|---|
| `./gradlew checkModuleRules` | OK (rules 1–4 and 8). Negative test: an injected `:feature → :data`, `:feature → :shared` and a `kotlinx.serialization` import in `:core:domain` were all reported |
| `./gradlew :core:domain:jvmTest :data:jvmTest` | 4 + 2 tests pass |
| `./gradlew :feature:testAndroidHostTest` | 1 test passes (every `Screen` key is registered in the `SerializersModule`) |
| `./gradlew :core:domain:iosSimulatorArm64Test :feature:iosSimulatorArm64Test` | pass |
| `./gradlew :androidApp:assembleDebug :androidApp:assembleRelease :androidApp:lintDebug` | pass |
| `./gradlew :shared:linkDebugFrameworkIosSimulatorArm64` | pass |
| `xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -destination 'generic/platform=iOS Simulator' build` | BUILD SUCCEEDED |
| `scripts/check-16kb.sh <release apk>` | OK, 30 arm64/x86_64 `.so` files |
| `scripts/check-privacy.sh <release apk>` | OK, with finding 3 |
| Emulator `Pixel_9_Pro_16k` (API 36, 16 KB pages) | Home shows the Room row "Room is working"; test tags appear as resource ids (`home_screen`, `home_task_row`, …); Home → Task → Focus → back → back works. Screenshot: `docs/spikes/s0/android-home-pixel9pro16k-api36.png` |
| Simulator iPhone 17, iOS 26.5 | Home shows the Room row. Screenshot: `docs/spikes/s0/ios-home-iphone17-ios26.5.png` |

## Provider scaffolds: confirmed API surfaces (2026-11-13)

These sections hold what was **confirmed from the resolved artifacts** for the three AI providers (compile-ready, unit
tested; device behaviour is still open). Method: `javap` on the AARs in `~/.gradle/caches`, `klib dump-metadata` on the
Llamatik iOS klib, the Llamatik `core-2.2.2-sources.jar` (SHA-256 matches the Gradle module metadata) plus its native
`llama_embed.cpp` at tag `v2.2.2`, and `FoundationModels.swiftinterface` from Xcode 26.6 (`iPhoneOS26.5.sdk`).

### S1 · API surface: Llamatik `com.llamatik:core:2.2.2` (LOCAL)

`LlamaBridge` is a common `expect object` (package `com.llamatik.core.platform`). Members used by `LlamatikEngine`:

| Member | Confirmed behaviour |
|---|---|
| `updateGenerateParams(temperature, maxTokens, topP, topK, repeatPenalty, contextLength, numThreads, useMmap, flashAttention, batchSize, gpuLayers = 0)` | Stores globals. `contextLength`, `numThreads`, `batchSize`, `gpuLayers` are read only by `initGenerateModel`, so **call it before init**. Sampling values are read at each generation. `useMmap` is stored but not applied; llama.cpp's default (`use_mmap = true`, no mlock) applies, which is what plan §6.6.1 wants |
| `initGenerateModel(path): Boolean` | Loads the model and creates the context. Fails (false) when the file is missing. Re-init with the same path is a no-op; a different path frees the old model first (iOS), so the engine always calls `shutdown()` before switching |
| `generateJsonStream(prompt, jsonSchema, GenStream)` | **Blocking**; callbacks run on the calling thread. `json_schema_to_grammar` → `llama_sampler_init_grammar`. **Clears the KV cache on every call** (`session_hard_reset_context`), so there is no prefix reuse on the JSON path. Sampler chain: grammar → penalties(repeat, present 0.10) → top-k → top-p → temp → `dist(LLAMA_DEFAULT_SEED)`, so the **seed is fixed** |
| prompt wrapping | The JSON path does **not** apply the chat template. A prompt that already looks chat-formatted (contains `user\n`, `<start_of_turn>`, …) is used as is; otherwise it appends "Return ONLY valid JSON…" to raw text. `LlamatikEngine` therefore renders with `applyChatTemplate(messages, addAssistantPrefix = true)` (the GGUF's template), with a ChatML fallback, and strips a leading textual BOS (`<|startoftext|>`) because tokenization adds BOS |
| `generateStream(prompt, GenStream)` | Same as above without grammar (used for warm-up and the speed probe) |
| `applyChatTemplate(List<Pair<role, text>>, addAssistantPrefix): String?` | Uses the GGUF's embedded template; null without a loaded model or template |
| `nativeCancelGenerate()` | Sets a global flag that the decode loop checks per token. The **next call resets it**, and a cancelled stream ends with `onComplete`, not `onError`. The engine repeats the cancel from `onDelta` if a cancel raced the start of a call |
| `GenStream.onError(message)` | Messages seen in source: `generator not ready`, grammar build error, `tokenize failed`, `decode prompt failed`, `sampler init failed` |
| `shutdown()` | Frees embed + generate models; resets the Kotlin-side "initialized" flags |
| KV / session APIs | `sessionSave/Load/Reset`, `generateContinue(Stream)`, `createSession()` → `LlamaSession` exist, but **none takes a grammar**. Not used |
| Context limits | Prompt truncated from the front if longer than `n_ctx - 8`; output = `min(n_ctx - prompt - 16, maxTokens)` |

Consequences in code: `LocalLlmEngine.supportsPrefixCache = false`; `warmUp()` runs a 1-token generation to page the
weights in; every manifest entry uses `PromptVariant.COMPACT` (plan §6.6.3 item 6); a retry halves the temperature
instead of changing the seed. **S1 on devices must re-measure G5 with COMPACT.** Llamatik `v2.3.0` exists on GitHub (not
on Maven Central at the time of writing); check whether it adds grammar + KV reuse before the contingency.

Android packaging (finding 1 of S0, re-measured on today's debug APK, which stores `.so` uncompressed):

| ABI | `.so` files | Uncompressed |
|---|---|---|
| arm64-v8a | 18 (16 Llamatik + sqlite + graphics) | 58.6 MB (Llamatik 57.3 MB, of which `libllama_jni.so` 39.5 MB) |
| armeabi-v7a | 12 | 47.2 MB |
| x86 | 12 | 55.0 MB |
| x86_64 | 12 | 54.7 MB |
| total | 54 | 215.5 MB |

`readelf -d` / `javap -c` findings that decide what can go:
- `libllama_jni.so` has `DT_NEEDED libwhisper.so` → **`libwhisper.so` cannot be excluded** (UnsatisfiedLinkError).
- Stable Diffusion and multimodal code are **statically linked into `libllama_jni.so`** (39.5 MB) → not excludable by
  packaging; only a source build of Llamatik without them, or the §6.6.4 lean JNI (5–7 MB), removes them.
- `libparakeet.so` is not `DT_NEEDED` by anything and no class calls `System.loadLibrary("parakeet")` (all four bridges
  load only `llama_jni`) → **safe to exclude** (0.15 MB per ABI).
- `libggml-cpu-android_armv8.0_1 … armv9.2_2.so` (7 × ~0.9 MB) are picked at runtime by ggml's backend loader → keep.
- `libomp.so` is needed by `libggml-base.so` → keep.

Recommendation for `androidApp/build.gradle.kts` (owned by the platform agent; AGP has no consumer-side packaging excludes
or ABI filters for libraries, so this cannot live in `:ai:provider-local`):

```kotlin
android {
    packaging {
        jniLibs {
            // Never loaded (not DT_NEEDED, no System.loadLibrary).
            excludes += "**/libparakeet.so"
            // LOCAL requires arm64 (eligibility NOT_ARM64), so 32-bit ABIs keep the app but drop Llamatik (~100 MB).
            // LlamatikEngine maps the UnsatisfiedLinkError to LOAD_FAILED if anything ever reaches it there.
            for (abi in listOf("armeabi-v7a", "x86")) {
                excludes += listOf("libllama*.so", "libggml*.so", "libwhisper.so", "libomp.so").map { "lib/$abi/$it" }
            }
        }
    }
}
// Release only: x86_64 devices are not arm64 either; keep x86_64 Llamatik in debug for emulator tests.
androidComponents {
    onVariants(selector().withBuildType("release")) { v ->
        listOf("libllama*.so", "libggml*.so", "libwhisper.so", "libomp.so")
            .forEach { v.packaging.jniLibs.excludes.add("lib/x86_64/$it") }
    }
}
```

With an AAB, Play's ABI splits already limit each user's download to one ABI; the excludes shrink the 32-bit and
x86_64 splits and the universal/sideload APK. Plain `abiFilters += "arm64-v8a"` would also work but makes the app
uninstallable on 32-bit-only devices, which plan §6.3.2 treats as "no LOCAL", not "no app".

Model files (plan §6.7), from the Hugging Face API file listing (`lfs.oid` = SHA-256), pinned commits:

| Entry | File | Bytes | SHA-256 | Commit |
|---|---|---|---|---|
| LFM2.5-1.2B-Instruct (primary) | `LFM2.5-1.2B-Instruct-Q4_K_M.gguf` | 730,895,168 | `b1b3de11…4b19b4f5` | `8ed28802…` |
| LFM2.5-350M (low-RAM) | `LFM2.5-350M-Q4_K_M.gguf` | 229,312,224 | `7e6f7264…95a6aed4` | `657e078c…` |
| Qwen3-1.7B (alt) | `Qwen3-1.7B-Q4_K_M.gguf` | 1,107,409,472 | `b139949c…fa181897` | `d7f544ee…` |
| Qwen3-0.6B (alt) | `Qwen3-0.6B-Q4_K_M.gguf` | 396,705,472 | `ac2d9771…780d524a` | `50968a44…` |

Full values are in `ModelManifest.kt`. Still TODO: R2 URLs (S5), Apple asset pack ids (S5b), bundled licence text
(Phase 6), Qwen3 sampling (S6).

#### Side-loading a GGUF on a real Android phone (debug build, channel E)

`DebugModelDelivery` watches `AppPaths.modelsDir` = `noBackupFilesDir/models` (D-21) and delivers the file once its size
equals the manifest size; `ModelManager` then verifies the SHA-256 exactly as for any channel.

```bash
# 1. Download the file once on the computer (pinned commit; the app never contacts Hugging Face):
curl -L -o LFM2.5-350M-Q4_K_M.gguf \
  https://huggingface.co/LiquidAI/LFM2.5-350M-GGUF/resolve/657e078c94084481950a2d555a941481f715536b/LFM2.5-350M-Q4_K_M.gguf
shasum -a 256 LFM2.5-350M-Q4_K_M.gguf   # 7e6f7264…a6aed4
# 2. Copy it into the debug app's private models dir (run-as works for debuggable builds):
adb push LFM2.5-350M-Q4_K_M.gguf /data/local/tmp/
adb shell run-as app.hopcrumb.debug mkdir -p no_backup/models
adb shell run-as app.hopcrumb.debug cp /data/local/tmp/LFM2.5-350M-Q4_K_M.gguf no_backup/models/
adb shell rm /data/local/tmp/LFM2.5-350M-Q4_K_M.gguf
# 3. In the app: Settings → helper → Download (or LocalModelController.download(id)). It verifies, then INSTALLED.
```

Use the 1.2B file (`LFM2.5-1.2B-Instruct-Q4_K_M.gguf`, commit `8ed28802…`) on a phone with ≥ 5.2 GiB total RAM; the RAM
gate offers only the 350M model below that. The file may be pushed before or after tapping Download (the delivery polls
every 2 s for 15 minutes).

### S2 · API surface: ML Kit `com.google.mlkit:genai-prompt:1.0.0-beta5` (PLATFORM, Android)

Confirmed with `javap` (`genai-prompt-1.0.0-beta5.aar`, `genai-common-1.0.0-beta5.aar`):

| Plan assumption (§6.4.1, 01 §1.2) | Confirmed |
|---|---|
| `Generation.getClient()` | `Generation.INSTANCE.getClient()` and `getClient(GenerationConfig)`; also `clearSessionTurnCount(String)` |
| `GenerativeModel` | interface; suspend `checkStatus(): Int`, `getBaseModelName(): String`, `getTokenLimit(): Int`, `isCachingFeatureAvailable()`, `isSystemPromptAvailable()`, `isStructuredOutputFeatureAvailable()`, `isThinkingModeAvailable()`, `getAvailableFeatures(): List<Int>`, `warmup()`, `countTokens(request)`, `generateContent(…)`, `clearImplicitCaches()`; `download(): Flow<DownloadStatus>`; `generateContentStream(request): Flow<GenerateContentResponse>`; `getCaches(): Caches`; `close()` |
| `generateContentRequest(TextPart(text)) { … }` | Builder (Kotlin DSL) properties: `temperature: Float?`, `seed: Int?`, `topK: Int?`, `candidateCount: Int?`, `maxOutputTokens: Int?`, **`promptPrefix: PromptPrefix?`** (confirmed), `cachedContextName`, `systemInstruction`, `enableThinking`, `sessionId`, `dynamicTools` |
| `PromptPrefix(text)` | `PromptPrefix(String)`; also `(String, cacheSystemInstruction, cacheTools)` |
| Response | `GenerateContentResponse.candidates: List<Candidate>`; `Candidate.text: String`, `finishReason: Int?`, `functionCalls` |
| `FeatureStatus` | `UNAVAILABLE 0`, `DOWNLOADABLE 1`, `DOWNLOADING 2`, `AVAILABLE 3` |
| `DownloadStatus` | `DownloadStarted(bytesToDownload: Long)`, `DownloadProgress(totalBytesDownloaded: Long)`, `DownloadCompleted` (object), `DownloadFailed(e: GenAiException)` |
| `GenAiException` | `getErrorCode(): Int`, plus `getRetryDelay(): Duration?`, `getAiCoreErrorCode()`, `getAiCoreErrorType()` |
| `Feature` | `SYSTEM_PROMPT`, `THINKING_MODE`, `PREFIX_CACHING`, `STRUCTURED_OUTPUT`, `FUNCTION_CALLING` |
| `ModelReleaseStage` | `STABLE`, `PREVIEW` (default config = STABLE) |

`GenAiException.ErrorCode` constants (all match the plan table): `UNKNOWN 0`, `REQUEST_PROCESSING_ERROR 4`,
`CANCELLED 7`, `NOT_AVAILABLE 8`, `BUSY 9`, `RESPONSE_PROCESSING_ERROR 11`, `REQUEST_TOO_LARGE 12`,
`RESPONSE_GENERATION_ERROR 15`, `NOT_SUPPORTED 16`, `PER_APP_BATTERY_USE_QUOTA_EXCEEDED 27`,
`BACKGROUND_USE_BLOCKED 30`, `NOT_ENOUGH_DISK_SPACE 501`, `NEEDS_SYSTEM_UPDATE 604`, `REQUEST_TOO_SMALL -100`,
`AICORE_INCOMPATIBLE -101`, and new ones the plan does not list: `INVALID_INPUT_IMAGE -102`, `CACHE_PROCESSING_ERROR -103`,
`STRUCTURED_OUTPUT_* -104…-106`, `AUDIO_BUFFER_OVERFLOW -107`, `MAX_TURNS_EXCEEDED -112` (all → UNKNOWN). Codes `601`
and `606` from the plan are **not named** in the AAR; they stay mapped to UNAVAILABLE. Not yet seen: whether
`getRetryDelay()` is set for BUSY (could replace the fixed 0.5/1/2 s backoff; check in S2 on device).

Still for S2 on a device: the exact `getBaseModelName()` strings for the allow-list (`ModelAllowList.androidModelPrefixes`
is empty, so Nano is "not yet supported" until a version passes the gate), whether `isCachingFeatureAvailable()` is
true on Nano v2/v3, `getTokenLimit()`, and the first-inference delay after `download()`.

How to check Nano on a real phone (debug build, `-Phopcrumb.includeNano=true`): install, open the app. Whenever `:ai:core` resolves tiers (app start / resume / before a request, via
`AiStatusRepository.refresh()`), the provider's `capability()` runs; in debug builds logcat tag `MlKitNano` then prints
`Nano base model=… tokenLimit=… prefixCaching=…` when the status is AVAILABLE. If the status is DOWNLOADABLE, "Set it up" (`AiStatusRepository.setUpPlatformModel()`)
starts the AICore download (Wi-Fi). Use a phone on Google's Gemini Nano / ML Kit GenAI supported-device list with AICore up to
date; UNAVAILABLE can be transient (fresh device, AICore config not fetched yet, unlocked bootloader), so re-check after
a while (plan §6.3.1).

### S3 · API surface: Foundation Models, iOS 26 SDK (PLATFORM, iOS)

Confirmed in `FoundationModels.swiftinterface` (Xcode 26.6) and by compiling `iosApp/iosApp/Bridges/*.swift`
(`swiftc -typecheck`, Swift 5 mode, iOS 26.0 simulator and device targets, zero diagnostics) and an `xcodebuild` of the
app with those files (BUILD SUCCEEDED):

| Plan item marked "must be checked in S3" | Confirmed |
|---|---|
| `SystemLanguageModel.default.availability` | `.available` / `.unavailable(UnavailableReason)` with `deviceNotEligible`, `appleIntelligenceNotEnabled`, `modelNotReady` (`@frozen` Availability; the reason enum is not frozen, so the bridge has a catch-all `case .unavailable`) |
| `supportsLocale(_:)` | `supportsLocale(_ locale: Locale = .current) -> Bool` |
| `contextSize` | `var contextSize: Int`, **back-deployed to iOS 26.0** (`@backDeployed(before: iOS 26.4)`); no `#available` needed. `tokenCount(for:)` is 26.4+ only |
| `prewarm()` | `prewarm(promptPrefix: Prompt? = nil)` on `LanguageModelSession` |
| `LanguageModelSession(instructions:)` | `init(model: = .default, tools: = [], instructions: String?)` |
| `GenerationOptions` | `init(sampling: SamplingMode? = nil, temperature: Double? = nil, maximumResponseTokens: Int? = nil)` |
| streaming | `streamResponse(to: String, generating: T.Type, includeSchemaInPrompt: = true, options:) -> ResponseStream<T>`; elements are `ResponseStream.Snapshot` with **`rawContent: GeneratedContent`**, and `GeneratedContent.jsonString` exists |
| `@Guide` argument order | `@Guide(description: String? = nil, _ guides: GenerationGuide<T>...)` — plan order is right; `.minimumCount`, `.maximumCount`, `.range(ClosedRange<Int>)` exist |
| `GenerationError` case names | `exceededContextWindowSize`, `assetsUnavailable`, `guardrailViolation`, `unsupportedGuide`, `unsupportedLanguageOrLocale`, `decodingFailure`, `rateLimited`, `concurrentRequests`, `refusal(Refusal, Context)`. The bridge matches them with a `switch` (not string matching); `unsupportedGuide` was missing from the plan list (→ UNKNOWN) |

Bridge behaviour: `prewarm(instructions)` creates and pre-warms a session that the next request with the same
instructions uses once (so the cached prefix is real; `supportsPrefixCache = true`); every request otherwise gets a fresh
session. `rateLimited` → BUSY_OR_QUOTA with `isQuota = true` (60-minute pause), `concurrentRequests` → busy.

Not verifiable in the simulator: actual availability (`deviceNotEligible` there), snapshot cadence, latency, and the
guided-JSON shape. I1/I2 devices with Apple Intelligence on are needed.

### Permission added: `RUN_USER_INITIATED_JOBS` (2026-11-14)

The helper download keeps running after the user leaves the app on Android 14+: while it is queued, transferring or
verifying, `ModelDownloadKeepAlive` (`:platform`) holds a **user-initiated data transfer job** (`setUserInitiated`)
whose notification is the download notification. The job does no work; it keeps the process at foreground priority so
the in-process transfer (`ModelManager`) is not killed. It is **not a foreground service** (D-23 holds: no Play
foreground-service declaration or video); the permission is a normal one. Released on pause, finish, failure and
cancel; Task Manager → Stop pauses the download. Below Android 14 nothing changes (a download stopped by process death
pauses and offers Resume at the next start). The future HTTP channel (plan §6.8 B) can run its transfer inside the same
job instead of a plain WorkManager worker, which would also lift the 10-minute worker limit.

### S1 · Device finding: Llamatik's JSON-schema path aborts the process (2026-11-14)

Real `LFM2.5-1.2B-Instruct-Q4_K_M.gguf` on the Pixel 6a (Android 17): loading, warm-up and the speed probe work (ARMv8.2
CPU backend, 4 threads, n_ctx 2048), but the first `generateJsonStream` call kills the app with SIGABRT:
`std::runtime_error: Unexpected empty grammar stack after accepting piece: {"` in `llama_grammar_accept_token`, called
from `llama_generate_json_schema_stream`. Cause, read in Llamatik's `llama_embed.cpp` at **v2.2.2 and v2.3.0
(identical)**: every generation loop calls `llama_sampler_sample()` (which already accepts the token into the chain,
grammar included) and then `llama_sampler_accept()` again, so the grammar consumes each token twice. A C++ throw cannot
cross JNI, so Kotlin never sees an exception. The plain `generateStream` has the same double accept but no grammar
(only a doubled repetition penalty), which is why warm-up and the probe survive.

Decision (owner, 2026-11-15): `LlamatikEngine` sends `OutputConstraint.JsonSchema` requests through the unconstrained
`generateStream`; the schema stays in the prompt and `IncrementalJsonParser` + `ReplyValidator` + the template fallback
handle bad output. `LlamatikEngineTest` pins this. With it, "Try it" and a real breakdown work on the Pixel 6a (first
step ≈ 9 s, five steps ≈ 10 s for an uncached task). Go back to the grammar path only after a Llamatik release drops the
second accept and passes a device run; the lean-JNI contingency (§6.6.4) stays the fallback if the eval shows too many
invalid replies. The fix upstream is one line (drop the extra `llama_sampler_accept`); filing it is the owner's call.

### S5 (partial) · HTTP model delivery, channels B and D (2026-11-15)

The owner wants the helper download in store builds but has no Play Console or paid Apple account yet, so AI packs (S5)
and Background Assets (S5b) cannot be verified. Built instead (works on both stores, needs only a bucket):

- `HttpModelDelivery` (`:ai:provider-local`, common code; Ktor OkHttp on Android, Darwin on iOS): `<file>.part` +
  `Range` / `If-Range` resume, atomic move, then the usual size + SHA-256 check in `ModelManager`. Wi-Fi only waits on
  metered networks (`NetworkStatus`: Android `NET_CAPABILITY_NOT_METERED`, iOS `NWPathMonitor` expensive/constrained)
  and stops a transfer that moves to one. Generic user agent, `Accept-Encoding: identity`, no cookies or parameters.
  Retries 4× with back-off; 2 minutes offline → `FAILED(NO_NETWORK)` (Retry). 16 unit tests (MockEngine).
- `DeliveryChoice`: `hopcrumb.modelDelivery=http` (now the default) + `hopcrumb.modelBaseUrl` (Android BuildConfig) /
  the iOS build setting `HOPCRUMB_MODEL_BASE_URL` (→ Info.plist `HopcrumbModelBaseURL`). No URL: debug side-loads as before; **release turns LOCAL off**, so no screen
  offers a download that cannot work. The Gradle build only accepts `https://` (or `http://127.0.0.1` for tests).
- Debug builds allow cleartext to `127.0.0.1` only (`androidApp/src/debug/res/xml/network_security_config.xml`).
- `scripts/fetch-models.sh` (pinned HF commit → `build/models/v1/`, size + SHA-256 checked) and `scripts/serve-models.py`
  (local stand-in for R2 with Range / If-Range / ETag, `--rate`, `--drop-after`). Owner steps: `docs/MODEL_HOSTING.md`.
- iOS (channel D): `IosBackgroundModelDelivery`, a **background `URLSession`** (`<bundle id>.helper-download`), so
  `nsurlsessiond` keeps transferring while the app is suspended or terminated. The finished file is moved into place in
  the delegate; pause cancels with resume data (`<file>.resume`); a fetch first adopts this file's running task; stale
  resume data falls back to a fresh download once. `AppDelegate` (`iOSApp.swift`) forwards
  `handleEventsForBackgroundURLSession` to `BackgroundDownloadEvents` (`:core:common`). The URL comes from the build
  setting `HOPCRUMB_MODEL_BASE_URL` → Info.plist `HopcrumbModelBaseURL`. The `BGContinuedProcessingTask` banner
  (`IosModelDownloadSurface`) still shows progress; Wi-Fi only maps to `allowsCellular/Expensive/ConstrainedNetworkAccess`.
- **iPhone 11 device run (2026-11-15, iOS 26, debug, free team).** Test-only URL: Hugging Face's pinned file for the
  350M model, passed to `xcodebuild` and not committed (the app never contacts Hugging Face otherwise, D-22): real
  HTTPS with a redirect to the CDN. Download from Settings → 229,312,224 bytes, verified, "Ready"; "Try it" answered in
  8 s with the 350M model (Llamatik works on iOS through the same unconstrained path). Pause → `.resume` saved, Resume
  → continued and finished, resume file removed. **Killed the app (SIGKILL) at 0 MB → the system finished the
  download with the app not running, relaunched it in the background about a minute later, the delegate moved the file
  into place, and opening the app showed "Your helper is ready".** UI driven with agent-device over USB (it cannot
  drive a phone connected only over Wi-Fi).
- **Pixel 6a device run (2026-11-15, debug build, `serve-models.py --rate 8 --drop-after 150` over `adb reverse`):**
  Settings → Delete helper → Download fetched the real 730,895,168-byte LFM2.5 1.2B file at ≈ 3 MB/s (wireless adb).
  Dropped connection at 150 MB → `206` retry 4 s later; Pause → part file stopped growing, Resume → `206`; force-stop at
  244 MB → reopening resumed on its own with `206` and the Home card showed "271 of 731 MB"; the rest finished with the
  app in the background. On-device SHA-256 `b1b3de11…b4f5` matched, `.part`/`.etag` were gone, the transfer job was
  released, Home showed "Your helper is ready", and "Try it" answered in 8 s.
- **Pixel 6a release-build run (2026-11-15, R8, signed with a throwaway upload key, test-only URL = Hugging Face's
  pinned 1.2B folder, passed with `-Phopcrumb.modelBaseUrl` and not committed):** Settings offered the download
  (URL set → LOCAL eligible). Download over HTTPS (redirect to the CDN) ran at ≈ 12 MB/s, verified, "The helper is
  ready." notification; "Try it" answered in 9 s ("Gather all trash bags from the kitchen floor"), no native crash.
  Delete → Download → force-stop at 33 MB → relaunch resumed at once (130 → 336 MB in 18 s) and finished verified.
  So R8 keeps Ktor/OkHttp, the keep-alive job and Llamatik's JNI working. "Helper licence" opens the in-app Licences
  screen with the bundled LFM text. The release APK passes `check-16kb.sh` (20 .so files) and `check-privacy.sh`
  (10 permissions; the `FoundationModelsBridge.swift` comment no longer names the PCC type). The release app was
  uninstalled afterwards.

## Release signing (plan §13.4)

`androidApp/build.gradle.kts` signs release builds with the Play upload key when one is configured: environment
variables `UPLOAD_KEYSTORE_PATH`, `UPLOAD_KEYSTORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD` (CI), or the
git-ignored `keystore.properties` at the repo root that `scripts/make-upload-key.sh` writes (owner, once). With neither,
release stays unsigned, as CI builds it today; a half-filled set fails the build. Checked: signed APK (`apksigner`
v2) and AAB (`jarsigner`) with a throwaway key; `signingReport` shows `Config: none` without one.

## Live Activity spike, free team (docs/plans/FOCUS_LOCK_SCREEN.md §8 step 0), 2026-11-15

**Go for iOS.** The free personal team (AF97PVM7U3) signs a WidgetKit extension and a Live Activity shows on the iPhone 11.

- `HopcrumbWidgets` app extension added through XcodeGen (`iosApp/project.yml`), bundle id `app.hopcrumb.debug.widgets`
  (Debug) / `app.hopcrumb.widgets` (Release), embedded in the app. Automatic signing created a profile for the
  extension too; no App Group, no extra entitlement.
- Launched with `xcrun devicectl device process launch … app.hopcrumb.debug -- -liveActivitySpike` (the `--` is needed,
  or devicectl reads the app argument as its own `-l`): `Activity.request` succeeded, `areActivitiesEnabled = true`.
- Owner checked the lock screen: the card shows the bird, the step text, the task title and the moving timer.
- Side fix: `BGTaskSchedulerPermittedIdentifiers` and `HopcrumbModelBaseURL` were only in `Info.plist`, so the next
  `xcodegen generate` would have dropped them; both now live in `project.yml` (with `NSSupportsLiveActivities`).

## Focus timer on the lock screen, Pixel 6a pass (docs/plans/FOCUS_LOCK_SCREEN.md §9), 2026-11-15

Debug build on the Pixel 6a (Android 17), task "call the dentist" (5 steps, 2-minute estimates).

| Check | Result |
|---|---|
| Background with Focus running | `PROMOTED_ONGOING`, `ProgressStyle` with 5 segments and the bird tracker, "Step 1 of 5", countdown, actions Done · +5 min · Pause, public version "Focus timer" with no text |
| **+5 min** from the shade | Applied (the step had just passed zero, so it restarted at 5:00 from now, as `FocusTimerEngine.addMinutes` defines for overtime) |
| **Pause** | "Paused · call the dentist", clock hidden, actions Resume · Done, end alarm cancelled |
| **Resume**, then **Done** | Alarm back; Done advanced to "Step 2 of 5" with a fresh countdown and the track at 1 |
| Lock screen | **First run: not shown.** The `focus_timer` channel was IMPORTANCE_LOW, and the Pixel's default "hide silent notifications" filters it off the lock screen even when promoted. **Fix:** new channel `focus_live` at IMPORTANCE_DEFAULT, still without sound or vibration (posts stay `setSilent`), the old channel deleted at start. Second run: the lock screen shows "Focus timer · Step 2 of 5 · 01:41"; this phone hides sensitive content on the lock screen, so the generic public version shows (no step text), as intended |
| Time runs out in the background | The notification counts up with "Time's up. No rush." and Done · +5 min. Exact alarms are not granted to the debug app on this phone, so the "Time's up" chime waits for the 10-minute window (existing v1 rule) |
| Setting "Show the step on the lock screen" off | The notification itself is only "Focus timer" (no step or task text), `VISIBILITY_PUBLIC` |
| **Done** on the last step from the shade | Steps 3, 4, 5, then the notification is gone; opening the app shows the Done moment |
| Status-bar chip | Not verified: `screencap` on this phone does not include the status bar. Check by eye at the next device pass |
| Dismissing the Live Update | Not tested on the device (covered by `FocusTimerSurfaceTest`) |

The setting was turned back on afterwards. No global setting was changed.

## Focus timer on the lock screen, iPhone 11 pass (docs/plans/FOCUS_LOCK_SCREEN.md §9), 2026-11-15

Debug build, free team AF97PVM7U3, iOS 26, task "reply to Sam about Saturday" (2 steps).

| Check | Result |
|---|---|
| Start Focus in the app | The Live Activity starts with it (the owner checked the lock screen): bird, step text, countdown with the Coral ring, two step dots, Done · +5 min · Pause |
| Overtime | Reopening a session whose step had run out: the card shows "Time's up. No rush." with a count-up and Done · +5 min |
| Buttons, first build | Every tap asked for Face ID / passcode, and nothing changed without unlocking. `authenticationPolicy` is now `.alwaysAllowed` (metadata: `authenticationPolicy 0`, `isAuthPolExplicit true`, `supportedModes 1` = background) |
| Buttons, after the fix | **+5 min applies while the phone stays locked** (owner: the card updated without unlocking). iOS still shows its unlock sheet on the tap. **Open:** the cause is unknown (not the "Allow Access When Locked" switch, which is on; no data-protection entitlement). Re-check on a paid-team build and another iPhone |
| Pause, Resume, Done | Re-checked on the next build (owner, phone locked): **all three work** |
| Crash found on the way | Tapping a Hopcrumb notification crashed the app: `IosNotificationDelegate` called the `didReceive` completion handler from a background coroutine ("Call must be made on main thread"). Fixed: the handler now runs on the main thread. A v1 bug, not part of this feature |
| Dynamic Island | iPhone 11 has none; covered by the SwiftUI previews in `FocusLiveActivity.swift` |

## Lock-screen e2e (docs/plans/FOCUS_LOCK_SCREEN.md §9 e2e), 2026-11-15

- **Android:** `e2e/tests/focus-lock-screen.e2e.ts` passes on the Pixel 6a twice in a row (about 14 s): start Focus, leave
  the app, open the shade, tap **+5 min** on the Live Update, come back, and the timer's planned total is 5 minutes
  longer. The engine refuses taps outside the app, so the shade tap goes through `adb shell input tap` at the node's
  bounds; the shade is collapsed before and after.
- **iOS:** agent-device cannot reach the lock screen. The same card shows at the top of Notification Center, which the
  session opens by targeting SpringBoard and panning down from the top edge; checked by screenshot (below). The
  lock-screen buttons stay a manual check.

## Time-blindness aids, device pass (docs/plans/TIME_BLINDNESS.md), 2026-11-15

| Check | Pixel 6a | iPhone 11 |
|---|---|---|
| Focus timer notification / Live Activity | Text: "clean my room · Done around 10:00 PM" (private version only) | First build: the title line was too narrow, so "book the denti…" cut the time off. Moved to the step row: "Step 3 of 5 · Done around 9:55 PM" |
| Home Now card | "Done around 9:55 PM" under "0 of 7 · about 30 min left" | "… 2 of 5 · about 8 min left, Done around 9:55 PM" |
| Focus screen | | "Done around 9:55 PM" under the task title |
| 12/24 h | Phone set to 12 h: "PM" | Phone set to 12 h: "PM" |
| Existing e2e (settings, focus controls, smoke) | 8 of 8 pass | |
| Learned estimates ("≈ you") | Needs 8 finished steps; covered by unit, VM and screen tests, not by hand | |


## v2 features 3–5 device pass (2026-11-16)

Pixel 6a (Android 17, `app.hopcrumb.debug`), iPhone 11 (iOS 26, personal team).

- **Room v1 → v2 migration**: the existing Pixel database opened as v2 on install; the app started normally. iPhone:
  installed over the previous build, launched, and kept running with the `HopcrumbWidgets` extension (now also
  holding the Brain dump control).
- **Focus companion (Pixel)**: overflow → "Work with me" shows the bird (pecking) beside "Step 1 of 5" with the
  start line "I've got my crumb. You've got your step." in a speech bubble; the step text and timer stay clear.
  "End for now" → T1 snackbar "Nice. I'll keep your spot."
- **Routines (Pixel)**: Routines screen lists the four starters; adding Morning puts "Today's routines · Morning ·
  0 of 5 · about 23 min left" on Home; T1 shows "Repeats: Every day" and "Done around …"; Start opens Focus.
- **Share to Hopcrumb (Pixel)**: `ACTION_SEND` text/plain "buy stamps" opened Brain dump with the text in the field
  and "Draft saved"; nothing was sorted.
- **Not checked by hand**: placing the widgets and the Quick Settings tile (they change the launcher and the shade,
  which stay the owner's), the iOS Control Center control and Siri phrase, a routine reminder firing, check-in
  timing over 10 real minutes, auto-advance on the device. Unit, ViewModel and data tests cover them.
- Checks: `check-privacy.sh` OK (10 permissions, no WorkManager), `check-16kb.sh` OK, iOS device build OK.

### Room sound (2026-11-16, Pixel 6a)
- Focus overflow → "Room sound · Off" → Rain: `dumpsys audio` shows Hopcrumb's `MediaPlayer` started (48 kHz stereo,
  `USAGE_MEDIA`) holding `GAIN_TRANSIENT_MAY_DUCK` focus. Home button: the player and the focus are released. Back to
  Focus: it plays again. "Off": stopped. Release APK keeps all four loops (renamed by resource shrinking).
- iPhone: build bundles the four `.m4a` loops and installs; playback not checked by ear.
- Note: one `installDebug` was run without `ANDROID_SERIAL` and installed the debug app on the connected SM-A057F;
  it was uninstalled straight away (the app was not on that phone before).

## S1 follow-up · Llamatik 2.4.0, native double-accept fork and output hardening (2026-11-19)

### VERIFIED
- `gradle/libs.versions.toml` now pins `llamatik = "2.4.0"` (was 2.2.2; released 16 Nov 2026,
  bundles llama.cpp v0.9.0). The only build-file consumer is
  `ai/provider-local/build.gradle.kts` (`implementation(libs.llamatik.core)`); the `androidApp`
  matches are unrelated `libllama*.so` packaging excludes. **Not yet verified:** a device/boot test
  or an APK build on 2.4.0 — this spike ran only the targeted host tests below.
- The double-accept is **still present in 2.4.0**, so the bump does not fix the abort. Checked in a
  shallow clone of tag `v2.4.0` (HEAD `20b0fd21…`):
  - `llama_embed.cpp` calls the redundant `llama_sampler_accept(sampler, tok)` at lines 703, 787,
    938, 1142, 1297 and 1450, always immediately after `llama_sampler_sample(...)`.
  - The vendored `llama.cpp/include/llama.h:1643–1651` documents `llama_sampler_sample()` as
    shorthand for `llama_sampler_apply()` **plus `llama_sampler_accept()`**, and
    `llama.cpp/src/llama-sampler.cpp:896` ends with an unconditional
    `llama_sampler_accept(smpl, token)`. The grammar therefore sees every token twice and throws
    `Unexpected empty grammar stack after accepting piece: {"` on the first object.
  - The submodules pinned by v2.4.0 are llama.cpp `cd959bae…`, whisper.cpp `d1be6fde…`,
    stable-diffusion.cpp `32d516c0…`. The six call sites are byte-identical in v2.2.2/v2.3.0;
    upstream llama.cpp issue #29715 is closed "not planned", and Llamatik issue #90 was
    misdiagnosed. No future bump fixes this.
- Llamatik is MIT licensed, so patching is straightforward; whisper.cpp and stable-diffusion.cpp
  are still compiled unconditionally into `libllama_jni.so` via `add_subdirectory` in
  `core/src/commonMain/cpp/CMakeLists.txt` (no release strip today).

### ATTEMPTED — fork patch, NOT published
- Cloned and patched under `tools/llamatik-fork/` (see its README for the exact diff and logs).
  The patch removes **only** the six redundant lines; the grammar sampler setup stays, and the
  MTP/speculative-decoding accepts at lines 998–1052 are untouched.
- `./gradlew :core:publishToMavenLocal` was attempted with the fork's 24 GB heap overridden to 4 GB
  and `LLAMATIK_SKIP_NATIVE_BUILD=1`. After 7 minutes it was still in
  `:core:buildCMakeRelWithDebInfo[arm64-v8a]` and was killed; **nothing was written to mavenLocal**.
  Causes: the skip flag only covers the desktop JNI, Android still builds all three native
  libraries for all ABIs, and the fork uses the legacy `com.android.library` plugin with AGP 9.
- Decision: the catalog stays on plain `2.4.0`. **Never** depend on the unpublished mavenLocal
  artifact. `LlamatikEngine` keeps routing `JsonSchema` requests through the unconstrained
  `generateStream`; switching back to `generateJsonStream` requires a published patched artifact
  **and** a passing real-device grammar run.

### IMPLEMENTED — app-layer hardening
- New `StructuredOutputGuard` in `:ai:provider-local` (pure Kotlin, no UI/native deps): strict-parse
  the assembled reply, then validate it against the JSON-Schema subset used by `JsonSchemas`
  (`type`, `required`, `properties`, `items`, min/max items, min/max length, min/max value).
  On failure it applies at most three deterministic repairs (strip fences → trim to first `{` /
  balanced last `}` → remove trailing commas outside strings) and re-validates. It returns either
  the validated JSON or a typed failure with a reason; truncated/garbage/`{"` starts are never
  returned as valid and never throw. Rationale: peer-reviewed arXiv:2609.23742 reports schema
  validity 78.6–92.9% → 100% with constrained decoding at only 1.6–3.7% throughput cost; until the
  native fix ships, this guard is the closest app-level substitute and bounds the failure mode.
  Tests: `StructuredOutputGuardTest` (valid, fenced, trailing commas, truncated, garbage, `{"`
  compound-token start, empty, schema mismatch, prose braces, repair cap).

### RECORDED — LFM3 alternative
- New `ModelManifest.LFM3_1_7B` added to `ALL` as an ALTERNATIVE. `CURRENT` is **unchanged**
  (LFM2.5 1.2B primary / 350M low-RAM); low-RAM devices keep the 350M model. Verified-quality
  fields as supplied by research: id `lfm3-1.7b-q4_k_m`, ~1.1 GB Q4_K_M, 256K native context,
  LFM Open License v1.0 ($10M revenue threshold), temp 0.1 / top-k 50 / repeat penalty 1.1,
  COMPACT + MESSAGES + GGUF_EMBEDDED. The app passes a **2048**-token cap to llama.cpp; the native
  262144 is kept in a new informational `nativeContextTokens` field (never used as `n_ctx`, which
  would allocate an impossible KV cache).
- **TODO / unverified:** exact HF byte length, SHA-256 (left `null` → no install outside debug
  side-loading), and 40-hex pinned commit (left `"TODO"`) for `LiquidAI/LFM3-1.7B-GGUF`. An eval
  run is needed before this can replace the primary. `Lfm3ManifestTest` pins the alternative's
  shape and the unchanged `CURRENT`.

## S5 · Play AI packs wired for the internal release (2026-11-21)

### VERIFIED
- `com.android.ai-pack` from AGP 9.3.3 builds both on-demand packs; `bundleRelease` gives a 975 MB AAB with
  `helper_primary/assets/LFM2.5-1.2B-Instruct-Q4_K_M.gguf` and `helper_small/assets/LFM2.5-350M-Q4_K_M.gguf`. The base
  module holds no model.
- `com.google.android.play:ai-delivery:0.2.0-beta01` (latest on Google Maven, Aug 2026; minSdk 24). API checked with
  javap: `AiPackManagerFactory.getInstance(Context)`, `fetch`, `getPackLocation(..).assetsPath()`, `removePack`,
  `cancel`, `registerListener`, `showConfirmationDialog(ActivityResultLauncher<IntentSenderRequest>)`.
- Merged-manifest facts (step 3): ai-delivery depends on `asset-delivery:2.3.0`, which adds `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC`, `WAKE_LOCK`, the disabled `AssetPackExtractionService` and
  `ExtractionForegroundService` (dataSync), and `SessionStateBroadcastReceiver` (guarded by INSTALL_PACKAGES). Nothing
  in the library enables the services; the Play Store does. No `AD_ID`, no new `INTERNET` source.
- Owner decision: accept those three permissions and that one service; check-privacy.sh allows a foregroundServiceType
  on `ExtractionForegroundService` only.

### NOT YET VERIFIED
- Download on a device. Local `bundletool --local-testing` was skipped (the standalone bundletool jar could not be
  fetched in that session); the first check is the internal testing track on the Pixel 6a: Download → progress →
  INSTALLED → a breakdown on LOCAL; Wi-Fi-only waiting; Pause/Resume (cancel + fetch again); Delete (`removePack`).

### Internal track, Pixel 6a (2026-11-21)
- 1.0.0 (build 2) from Play: the helper pack downloaded and Play started the app's `ExtractionForegroundService` to
  unpack it (so that merged service is used, not dormant).
- Update to 1.0.1 (build 3), uploaded minutes earlier: the Play Store showed about 759 MB and re-downloaded the full
  731 MB pack, although it was installed and unchanged. Google's AI pack docs promise patching for unchanged packs.
  Check again with build 4 after Play has had hours to build patches; if packs still re-download on every update,
  switch Android to `hopcrumb.modelDelivery=http` (R2), where the file survives updates.
- 1.0.1 (build 3) after the update: Settings showed the helper as "Not downloaded" although Play had the pack. The app
  recorded the missing file at its first start after the update (or never recorded INSTALLED) and never asked Play
  again. Tapping Download found the pack at once (verify only, no transfer). Fix in build 4: `ModelDelivery.storeManaged`
  (true for Play AI packs) lets `reconcile()` adopt a pack it finds, through the usual verify step.
- The first generation then aborted the runtime: R8 had renamed Llamatik's `GenStream` callbacks, which
  `libllama_jni.so` looks up by name (`NoSuchMethodError onDelta(Ljava/lang/String;)V`). It fired in the speed check
  right after INSTALLED. Fix in build 4: keep rule in `androidApp/proguard-rules.pro`. Debug builds never showed it.
- 1.0.1 (build 4) from Play: no crash, the helper stayed INSTALLED across the update, and the update installed in about
  30 s (the 731 MB pack was not downloaded again). But brain dump and breakdown still never used the helper:
  - R8 removed `CommonComponentRegistrar.<init>()` (ML Kit discovers components reflectively, like Firebase), ML Kit
    never initialised and `GenerativeModel.checkStatus()` never answered, so `DefaultAiStatusRepository.resolve()` hung
    on the PLATFORM check and the tier stayed NONE ("Checking what your phone can do…" forever). Fixes (build 5): keep
    rule for `ComponentRegistrar` constructors; the PLATFORM check now times out after 3 s as UNKNOWN.
  - Independent of R8 (debug builds too): `BrainDumpViewModel` opened Review with the dump id only and
    `ReviewViewModel` re-split the raw text with the rule splitter, discarding the AI titles. The 1.2B model's reply was
    fine (`{"tasks":[{"title":"Call dentist about tooth"}, …]}`, 7 titles). Fix: the proposal and its split method
    travel in the `ReviewTasks` key; saved dumps now record AI_LOCAL / AI_PLATFORM.
- Checked on the Pixel 6a with the new `r8check` build type (release R8 output, debuggable, `app.hopcrumb.r8`, model
  side-loaded): the sample dump gives 7 tasks in 13–14 s; "Break it down" gives 5 steps in 27 s. One run directly after
  an install fell back to the rule split after 5 s; not reproduced in five later runs.
- 1.0.1 (build 5) from Play: the update downloaded about 760 MB (the pack again), and right after it Settings showed
  no helper although the app's user data was 733 MB. After a force-stop and relaunch the same build adopted the pack
  ("Ready"), and "Sort it out" gave 4 AI tasks in about 10 s. So the pack arrived after the first start's only look:
  Play installs an updated pack after the app itself, and `reconcile()` looked for a store-installed file once per
  process. Fix in build 6: later `reconcile()` calls (every tier check: brain dump, breakdown, Settings) look again
  while the state is NOT_INSTALLED and no transfer runs. The look is local (`getPackLocation`), no Play request.
- Update to build 6, offered 7 minutes after the release: about 750 MB again, so 3 of 4 updates re-downloaded the
  unchanged pack (only 3→4, installed after Play had refused the update for about 10 minutes, did not). Patch timing on
  Play's side is not something the app controls, so from build 7 the app takes the file out of Play's hands:
  `DetachingStoreDelivery` moves the delivered (or update-installed) GGUF into `no_backup/models/<id>-v<version>/`
  (a rename on the same partition) and calls `removePack`, so the pack is no longer installed and app updates skip it.
  Expected: the update to build 7 may still download it (the pack is still installed under build 5/6); the update
  after build 7 has started once should be about 28 MB. Check that on the next update.
- Update to build 7 (2026-11-22): Play showed 759 MB for about 15 minutes after the upload, then 20 MB; updating then
  downloaded 19.6 MB (base + arm64 config, no pack) and installed in seconds. So patches are built some time after
  a release, and an update taken before that downloads the full pack. At the first start, build 7 moved the GGUF and
  called `removePack(helper_primary)` (Play: `removeModule for package: app.hopcrumb`); user data stayed at about
  733 MB, Settings showed "Ready", and after a cold start the AI wrote the breakdown steps from the moved file. Still to
  see: the next update should not include the pack at all, whenever it is taken.
- Update to 1.0.2 (build 8), taken minutes after the upload: Play offered 29 MB at once and downloaded 27.8 MB (base,
  dex metadata, arm64/en/xxhdpi configs; no `helper_primary`), installed in seconds; the helper stayed "Ready". The
  detached model is no longer part of app updates.
- Delete → Download on 1.0.2: "Delete helper" freed the space (810 → 78 MB) and called `removePack`; Download fetched
  the pack from Play (731 MB in about 2.5 min), then the app moved the file and removed the pack again
  (`removeModule` right after `notifyModuleCompleted`); 810 MB used, "Ready", and a cold-start brain dump gave 4 AI
  titles in 9 s.
