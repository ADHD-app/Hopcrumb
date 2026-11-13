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
