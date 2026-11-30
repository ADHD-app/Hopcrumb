# Hopcrumb

**Break big tasks into tiny steps.** Hopcrumb is an ADHD-friendly task app for Android and iOS. You dump everything
on your mind, Hopcrumb turns it into separate tasks, and each task becomes a short list of small, concrete steps that
you work through one at a time with a visual focus timer.

Everything you type or say stays on your phone: no account, no cloud, no ads, no analytics.

## Demo

<p align="center">
  <a href="docs/media/hopcrumb-demo.mp4">
    <img src="docs/media/hopcrumb-demo.gif" width="300" alt="Hopcrumb demo: brain dump, review, template steps, focus timer with the bird companion, I'm stuck sheet and the done moment">
  </a>
  <br>
  <sub>Brain dump → review → tiny steps → focus → done. Recorded on a Pixel 6a, played at 3× speed.
  <a href="docs/media/hopcrumb-demo.mp4">Watch the MP4</a> (1.5× speed).</sub>
</p>

## Screenshots

All screenshots are from a Pixel 6a running the debug build. This phone has no on-device AI model, so the splits come
from rules and the steps from the built-in templates.

### Light

| Home | Now and routines | Brain dump | Review tasks |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/light/01-home.png" width="200" alt="Home with the What now card"> | <img src="docs/screenshots/light/01-home-list.png" width="200" alt="Home with the Now card, today's routines and ready tasks"> | <img src="docs/screenshots/light/02-brain-dump.png" width="200" alt="Brain dump with four lines"> | <img src="docs/screenshots/light/03-review.png" width="200" alt="Review tasks split from the dump"> |
| **Tiny steps** | **Focus with the companion** | **I'm stuck** | **Done** |
| <img src="docs/screenshots/light/04-steps.png" width="200" alt="Task with template steps and time estimates"> | <img src="docs/screenshots/light/05-focus.png" width="200" alt="Focus timer with the bird companion"> | <img src="docs/screenshots/light/06-stuck.png" width="200" alt="I'm stuck sheet with a tiny first step"> | <img src="docs/screenshots/light/07-done.png" width="200" alt="Done moment with the bird"> |
| **Brain weather** | **Routines** | **Settings** | |
| <img src="docs/screenshots/light/08-brain-weather.png" width="200" alt="Brain weather sheet"> | <img src="docs/screenshots/light/09-routines.png" width="200" alt="Routines with starter routines"> | <img src="docs/screenshots/light/10-settings.png" width="200" alt="Settings"> | |

### Dark

| Home | Brain dump | Review tasks | Tiny steps | Focus |
|:---:|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/dark/01-home.png" width="160" alt="Home in dark theme"> | <img src="docs/screenshots/dark/02-brain-dump.png" width="160" alt="Brain dump in dark theme"> | <img src="docs/screenshots/dark/03-review.png" width="160" alt="Review tasks in dark theme"> | <img src="docs/screenshots/dark/04-steps.png" width="160" alt="Steps in dark theme"> | <img src="docs/screenshots/dark/05-focus.png" width="160" alt="Focus timer in dark theme"> |
| **I'm stuck** | **Done** | **Brain weather** | **Routines** | **Settings** |
| <img src="docs/screenshots/dark/06-stuck.png" width="160" alt="I'm stuck sheet in dark theme"> | <img src="docs/screenshots/dark/07-done.png" width="160" alt="Done moment in dark theme"> | <img src="docs/screenshots/dark/08-brain-weather.png" width="160" alt="Brain weather in dark theme"> | <img src="docs/screenshots/dark/09-routines.png" width="160" alt="Routines in dark theme"> | <img src="docs/screenshots/dark/10-settings.png" width="160" alt="Settings in dark theme"> |

## Features

**Core loop**
- **Brain dump**: type or dictate (on-device speech recognition only). The dump is split into separate tasks you can
  review, edit and save.
- **Tiny steps**: each task gets a short list of concrete steps with time estimates, written by on-device AI where the
  phone supports it, or from 16 built-in templates everywhere else. "Make it smaller" splits a step again.
- **Focus**: one step at a time with a visual timer that keeps running in a notification and on the lock screen
  (Android Live Updates, iOS Live Activity).
- **I'm stuck**: an even tinier first step and a 10, 20 or 30 second starter.
- **Done moment**: a small celebration, with no streaks and no guilt.

**Help for hard days (v2)**
- **What now**: one good place to start, plus a smaller plan for low days.
- **Brain weather**: say how your energy and mood feel; the plan fits the day. Guilt-free pause days.
- **Focus companion**: a little bird that works beside you, gentle check-ins and optional room sounds.
- **Time you can see**: "done around 4:35" on tasks and in Focus; estimates learn from how long steps really take.
- **Routines**: repeat a task daily, on weekdays or on chosen days; starter routines included.
- **Quick capture**: home screen widgets, a Quick Settings tile and "Share to Hopcrumb" on Android; a Control Center
  brain dump control on iOS.

**Gentle by design**: optional reminders with quiet hours, light and dark themes, large text and screen reader labels,
and free JSON / Markdown export with JSON import.

## How the steps get written

Hopcrumb picks the best tier the phone has and falls back without a network:

| Tier | Android | iOS |
|---|---|---|
| Built-in AI | Gemini Nano through ML Kit GenAI Prompt API | Apple Foundation Models (iOS 26) |
| Downloaded helper | LFM2.5 1.2B or 350M (GGUF, Q4_K_M) run with llama.cpp through Llamatik; delivered as on-demand Play AI packs | Same models, downloaded over HTTPS |
| No AI | Rule-based splitting plus 16 templates | Rule-based splitting plus 16 templates |

The helper is optional, shows its size before downloading, and only downloads when the user asks.

## Tech stack

| Area | Choice |
|---|---|
| Language | Kotlin 2.4 (Multiplatform), Swift for the iOS shell, widgets and AI bridges |
| UI | Compose Multiplatform 1.12, Material 3, one shared UI for Android and iOS |
| Navigation | Navigation 3 (typed, serializable screen keys) |
| Architecture | Clean Architecture: domain use cases and ports, MVVM with `ViewModel` + `StateFlow`, unidirectional events |
| DI | Koin 4.2 |
| Database | Room 3 (KMP) with the bundled SQLite driver |
| Preferences | DataStore Preferences |
| Async | Kotlin Coroutines and Flow, kotlinx.serialization, kotlinx-datetime |
| On-device AI | ML Kit GenAI Prompt API (Gemini Nano), Apple Foundation Models, Llamatik (llama.cpp) for the downloaded helper |
| Model delivery | Play for On-device AI (AI packs) on Android, Ktor client over HTTPS on iOS |
| Platform | Android notifications, exact alarms, Live Updates, RemoteViews widgets, Quick Settings tile; iOS Live Activity and Control Center control (WidgetKit), AVFoundation, Speech |
| Animation | Compottie (Lottie for Compose Multiplatform) |
| Logging | Kermit |
| Build | Gradle with convention plugins in `build-logic`, version catalog, AGP 9.3, KSP, XcodeGen for the iOS project |
| Testing | kotlin-test, Turbine, Compose UI tests on Robolectric, Room testing, Ktor mock client, [e2e](https://e2e.com) with agent-device on real phones |
| CI | GitHub Actions: module rules, host tests, lint, release build, 16 KB page-size check, privacy check |

Targets: Android 8.0+ (minSdk 26, targetSdk 36, compileSdk 37) and iOS 26+.

## Project structure

```
androidApp/            Android application: entry point, widgets, Quick Settings tile, notifications wiring
iosApp/                iOS application (XcodeGen): Swift app shell, Live Activity, Control Center control, Foundation Models bridge
shared/                Umbrella module: Koin graph and the framework exported to iOS
feature/               Compose screens and ViewModels (home, braindump, review, task, focus, done, routines,
                       onboarding, settings, ...)
core/domain            Entities, repository ports and use cases (pure Kotlin)
core/common            Shared utilities
core/designsystem      Theme, components, strings and other resources
core/testing           Fakes and test helpers
data/                  Room database, DataStore, repositories, built-in templates, export / import
ai/core                Prompts, streaming JSON parser, validators, safety checks, rule splitter, tier resolver
ai/provider-mlkit      Gemini Nano provider (Android)
ai/provider-local      Downloaded helper: model manager, downloader, Llamatik engine
ai/provider-apple      Foundation Models provider (iOS, through the Swift bridge)
bridge/                Kotlin/Swift bridge interfaces
platform/              Notifications, alarms, timer surfaces, speech, sound, files, device info (Android + iOS)
aipack-helper-*        Play AI pack modules that carry the helper models in the release bundle
tools/eval-report      Eval report generator for the step-writing quality gate
e2e/                   End-to-end tests on real devices
scripts/               Privacy, 16 KB, model fetch and local model server scripts
docs/                  Plans, spike results, store text, test tags
```

Module boundaries are enforced by `./gradlew checkModuleRules`.

## Build and run

Requirements: JDK 17+, Android SDK 37, Xcode 26 for iOS, and `brew install xcodegen` if you change `iosApp/project.yml`.

```bash
# Android debug build on a connected phone
./gradlew :androidApp:installDebug

# Host tests (all modules)
./gradlew jvmTest testAndroidHostTest

# Release checks
./gradlew :androidApp:assembleRelease -Phopcrumb.modelDelivery=http
scripts/check-16kb.sh androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk
scripts/check-privacy.sh androidApp/build/outputs/apk/release/androidApp-release-unsigned.apk
```

iOS: open `iosApp/iosApp.xcodeproj` in Xcode and run the `iosApp` scheme. A Run Script phase builds the Kotlin
framework.

To test the helper download with a debug build, serve the models locally:

```bash
scripts/fetch-models.sh
python3 scripts/serve-models.py
adb reverse tcp:8765 tcp:8765
./gradlew :androidApp:installDebug -Phopcrumb.modelBaseUrl=http://127.0.0.1:8765/v1/
```

Useful Gradle properties (`gradle.properties`): `hopcrumb.includeNano`, `hopcrumb.localTierEnabled`,
`hopcrumb.modelDelivery` (`aipack` or `http`) and `hopcrumb.modelBaseUrl`.

## Privacy

- No analytics, crash reporting, ads or accounts. `scripts/check-privacy.sh` fails the build if a tracking SDK or an
  unexpected permission appears in the APK.
- Tasks, steps and brain dumps are stored and processed on the device and are never uploaded.
- The network is used only to download the optional helper, and by ML Kit on phones with Gemini Nano.

Hopcrumb is a productivity tool, not a medical device. It does not diagnose, treat, cure or prevent ADHD or any other
condition.
