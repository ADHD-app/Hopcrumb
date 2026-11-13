# Agent brief: Day-1 build push

Normative plan: `/Volumes/external/AndroidStudioDownload/vsCodeProjects/ADHD-app-idea/ADHD-app-KMP-plan.md` (the plan wins over everything else; research files referenced as `05 §x` are in `.../ADHD-app-idea/planning-research/`).
Project root (repo): `/Volumes/external/AndroidStudioDownload/StudioProjects/kmp/adhd-app` (plan calls it `adhd-steps/`; `rootProject.name = "hopcrumb"`).

## Day-1 scope (what "done" means today)

IN:
- Phase 1 foundation: all modules of plan §4.2, convention plugins, version catalog §3.2, `checkModuleRules`, scripts `check-privacy.sh`, `check-16kb.sh`, a GitHub Actions workflow file.
- Domain model, ports, use cases (§5.1) with unit tests.
- `:data`: Room 3 schema v1 (§5.2), DataStore (§5.3), repositories, `BuiltInTemplates` (§7.4), JSON + Markdown export (§5.5).
- `:ai:core` (§6.1–6.5, 6.9): prompts A–D, IncrementalJsonParser, ReplyValidator, SafetyChecker, RuleSplitter, TemplateMatcher, TierResolver, TieredStepWriter (NONE path real; PLATFORM/LOCAL through `AiProvider` interface with fakes), eval set JSON + gate functions.
- Phase 2 NONE core loop UI: Home, Brain dump, Review/split, Task detail (templates, write own steps), step editing, Focus timer, Done moment.
- Phase 3 subset: Settings (theme, focus prefs, export, delete all, Your numbers, licences/about), Safety sheet X1 + disclaimers, Onboarding O1, basic reminders + notification channels (Android), backup rules.
- Platform: Android `:platform` implementations (notifications, alarms, timer surface, DeviceInfo, AppPaths, foreground state, export via SAF), iOS `iosMain` implementations callable from Kotlin.
- iOS app (Xcode project, direct integration §12.2) running the same Compose UI on simulator and a real iPhone.
- Compile-ready scaffolds (behind the D-31 Gradle switches) for `:ai:provider-mlkit` (MlKitNanoProvider §6.4.1) and `:ai:provider-local` (LocalLlmEngine interface + Llamatik engine §6.6). Real-device behaviour is verified later.
- E2E tests (e2e-inc/e2e + agent-device) for the core loop on Android and iOS.

OUT today (later phases): Play Billing / StoreKit / Plus content, voice input, Live Activities / Live Updates polish, model download delivery (AI packs / R2 / Background Assets), human-scored eval, store compliance, closed test, Foundation Models bridge beyond a stub.

## App identity (final, plan §0.5, OD-8)
- App name **Hopcrumb**. Kotlin base package and namespaces `app.hopcrumb` (`app.hopcrumb.core.domain`, `app.hopcrumb.data`, `app.hopcrumb.ai`, `app.hopcrumb.feature.<name>`, …).
- Android applicationId `app.hopcrumb`; debug builds `app.hopcrumb.debug`. iOS bundle id `app.hopcrumb`. App Group `group.app.hopcrumb`.
- DB file `hopcrumb.db`. Gradle properties `hopcrumb.includeNano`, `hopcrumb.localTierEnabled`, `hopcrumb.modelDelivery`. Convention plugins `hopcrumb.kmp.*`, `hopcrumb.android.app`.
- Git remote `origin` = https://github.com/ADHD-app/Hopcrumb.git (private). Agents never push; the orchestrator pushes.

## Ground rules for every agent
- Own only the modules/files your task names. Do not edit other modules except to fix a compile break you caused; tell the orchestrator about anything else.
- Do not change pinned versions in `gradle/libs.versions.toml` without reporting why (a pin that does not resolve is a valid reason; record the replacement in `docs/spikes/RESULTS.md`).
- Machine has 16 GB RAM: build only the modules you touch (`./gradlew :module:task`), never `./gradlew build` in parallel with others unless asked. Prefer `jvmTest` / `testAndroidHostTest` over iOS targets while iterating; run `iosSimulatorArm64Test` once at the end.
- Every user-facing string in `:core:designsystem` resources; accessibility rules of plan §7.1 apply.
- Add stable test tags / content descriptions on interactive elements (`Modifier.testTag("...")` + `semantics { testTagsAsResourceId = true }` at the root on Android) so e2e can locate them. Tag naming: `screen_element`, e.g. `home_add_button`, `dump_text_field`, `focus_done_button`.
- No analytics/crash SDKs, nothing from plan §3.3.
- **Android testing runs on the user's real phone (USB or wireless adb), never an emulator.** Current phone: Pixel 6a, serial `2B171JEGR11436`, Android 17 / API 37, ~6 GB RAM. Always pass `-s <serial>` / `ANDROID_SERIAL`; only clear or uninstall `app.hopcrumb.debug`; never change other apps or global settings. iOS uses the simulator until the user's iPhone is set up (always set `E2E_IOS_DEVICE` so runs never land on the paired phone by accident).
- Commit your work with git when your task is green (message prefix = your area, e.g. `data: …`).
