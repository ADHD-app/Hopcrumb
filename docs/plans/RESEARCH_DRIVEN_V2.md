# Research-driven v2 — implementation plan

Branch: `feature/research-driven-v2` (from `feature/routines`).
Research source: the 10-agent report delivered 2026-11-19 (see thread). Every claim below is backed by
that report; vendor-reported figures are labelled as such there.

## Core value — do not break

Hopcrumb is a **privacy-first, on-device, no-account, shame-free ADHD companion**. Its core loop is
`brain dump → AI splits into steps → task detail → focus timer → done moment`, plus routines,
time-blindness support, widgets and a focus companion. Anything added here must:

1. keep working **offline / on-device** (no new cloud calls, no new SDK that phones home);
2. add **no analytics, no crash SDK, no account**;
3. be **optional and configurable** — never nag, never punish absence, never show a breakable streak;
4. keep the existing loop and its test tags intact (e2e depends on them).

Already shipped (do NOT re-implement): Live Activity on iOS + ongoing focus notification on Android
(`LiveActivityDriver`, `AndroidFocusTimerSurface`), download progress on Home/Settings/notification,
Done moment, StuckSheet, routines, time blindness, widgets, ambient sounds.

## Workstreams

### A. On-device AI hardening (highest priority)

| ID | Task | Decision |
|---|---|---|
| A1 | Upgrade `com.llamatik:core` 2.2.2 → **2.4.0** | Do it. Bundles llama.cpp v0.9.0, KV reuse on the unconstrained path, flash-attention toggle. |
| A2 | Fix the **double `llama_sampler_accept`** grammar crash | Fork/vendor Llamatik (MIT) and delete the redundant call at `llama_embed.cpp:787` and `:1142`. Verify byte-identical in 2.2.2/2.3.0/2.4.0 first. Time-box the source build; if it cannot be built here, land the exact patch + an app-layer `StructuredOutputGuard` (validate + bounded repair of unconstrained JSON) and document. |
| A3 | Enable **constrained JSON decoding** once A2 lands | Peer-reviewed: 78.6–92.9% → 100% schema validity at 1.6–3.7% throughput cost. Keep value checks in code; semantic failures are CD-resistant. |
| A4 | Model upgrade | Evaluate LFM3-1.7B (Oct 2026, ~1.1 GB, 256K ctx, same license/sampling) behind a manifest entry; do not silently replace the shipped pair. Keep LFM2.5-350M for low RAM, hardened by A3. |
| A5 | Trim `.so` | In the fork, make whisper.cpp / stable-diffusion.cpp CMake subdirs conditional (they are linked unconditionally today). |
| A6 | Platform tier | iOS: enable behind `availability` + variant gate + eval. Android: keep allow-list empty; pin SDK deliberately (beta3/beta4 collapsed availability 8.7% → 0.6–1.4%). |
| A7 | Delivery | Keep R2. **Urgent:** migrate iOS off deprecated ODR to Background Assets self-hosted packs (ASC stops accepting new ODR uploads early 2027). |

### B. Five new features (demand × feasibility × fit)

1. **B1 — On-device voice brain dump.** Speech-to-text already bundled via whisper.cpp in Llamatik's
   `.so`. Add mic capture + on-device transcription to the existing dump entry; feed the transcript into
   the existing splitter. Gate Android `SpeechRecognizer` on `isOnDeviceRecognitionAvailable()` (API 33+)
   or use bundled whisper; iOS `SpeechAnalyzer` (iOS 26). Never route to a cloud STT.
2. **B2 — "What now?" one clear next step.** Single-shot ranking over local tasks → JSON
   `{"top":[ids],"baseline":[ids],"reason":"…"}`. Show an "ideal + baseline" pair so users stop
   hating themselves for not finishing everything. Reuse A3 for schema-safe output.
3. **B3 — Brain Weather (mood / energy-aware planning).** One-tap mood/energy check-in; re-rank the
   dumped steps for current capacity and offer a guilt-free pause day. Prefer deterministic rendering
   where possible. **Sensitive health data: local-only, opt-in, explicit delete, configurable salience.**
4. **B4 — Ambient co-presence focus rooms.** Extend the focus companion: silent "focusing now" presence,
   opt-in, no camera/surveillance, one-line intention at start, configurable cue salience. Demand is
   strong (35.3% dream feature); efficacy evidence is mixed (no ADHD RCT) — copy must not overclaim.
5. **B5 — "First Tiny Step" starter.** Strongest community signal (task-initiation paralysis). Upgrade
   the existing StuckSheet with an AI-generated *single physically trivial first action* + optional
   10–30 s starter timer. This is the existing splitter with a tighter constraint.

Cross-cutting rule: **no breakable streaks / leaderboards / punishment for absence.** Use cumulative
counters and milestone badges only.

### C. Test strategy

- Unit: every new ViewModel/port gets host tests (`testAndroidHostTest` / `jvmTest`); A2/A3 get golden
  JSON tests including malformed-model output, cancellation, and the `{"` compound-token case.
- Compose: screen tests with stable `testTag("screen_element")` names and accessibility semantics.
- E2E (`e2e/tests/**/*.e2e.ts`): add suites for B1–B5; keep all existing tags and flows green. The
  engine installs nothing — tests assume a locally installed debug build. Android runs on the real
  phone (never an emulator); iOS on the named simulator unless `E2E_IOS_DEVICE` is set.
- Regression guard: a "core loop" e2e suite must stay green after every workstream (smoke, split,
  focus controls, settings).

## Parallel execution & file ownership

Workstreams run as parallel sub-agents with **disjoint owned trees**. Agents may create NEW files
anywhere but may only EDIT files inside their own tree. Shared existing files (navigation keys/entries,
`FeatureModule.kt`, Koin modules, existing string resources) are integrated by the orchestrator after
each agent reports the exact additions required.

| Agent | Owns (edit) | Adds new files in |
|---|---|---|
| A — AI runtime | `gradle/libs.versions.toml`, `ai/provider-local/**`, `ai/core/**`, `scripts/**`, `docs/spikes/RESULTS.md` | `tools/llamatik-fork/**` |
| B — Voice | `feature/src/commonMain/.../braindump/**`, `platform/src/{androidMain,iosMain,commonMain}/**/voice/**` | own strings file, own tests |
| C — What now + Brain Weather | `feature/src/commonMain/.../home/**`, `feature/src/commonMain/.../task/**` | own strings file, own tests |
| D — Focus rooms + First Tiny Step | `feature/src/commonMain/.../focus/**` | own strings file, own tests |
| E — E2E | `e2e/**` | new `.e2e.ts` suites |

## Definition of done

- `./gradlew :feature:testAndroidHostTest :data:jvmTest :platform:testAndroidHostTest :ai:core:jvmTest`
  green; relevant `compileKotlinIosArm64` green.
- `e2e` typecheck green; new suites added; core-loop suite still green on device.
- No new analytics/network SDK, no new permission without a user-facing reason.
- This plan updated with actual outcomes and any deviations.

## Actual outcomes (2026-11-19)

| Workstream | Result |
|---|---|
| A1 Llamatik 2.4.0 | Done. Version catalog updated; `:ai:*` tests green. |
| A2 native patch | Verified from source at v2.2.2/v2.3.0/v2.4.0: six redundant `llama_sampler_accept` calls. Exact 6-line patch + README recorded in `tools/llamatik-fork/`. Source build/publish was time-boxed and did NOT complete (CMake native build killed), so the catalog stays on published 2.4.0. No build depends on an unpublished artifact. |
| A3 constrained decoding | NOT enabled (blocked by A2). App-layer `StructuredOutputGuard` added instead with 9 tests (schema validation + bounded repair + `{"` case). |
| A4 LFM3 | Added as an ALTERNATIVE manifest entry only; `CURRENT` unchanged (exact size/SHA/commit still TODO). |
| A5 `.so` trim | Not done (requires publishing the fork). Recorded in the fork README. |
| A6 platform AI | No change this wave: iOS enablement and Android allow-list work remain as separate gated tasks. |
| A7 delivery | Not changed: ODR migration remains outstanding (separate store-account task). |
| B1 voice | Done. Reused the existing `SpeechToText` port; real on-device implementations on Android/iOS, Dictate UI on BrainDump, transcript goes through the existing splitter. |
| B2 What now | Done. Deterministic ranking with ideal + baseline + reason; optional on-device rationale port is unimplemented, so the shipped UI is 100% resources. |
| B3 Brain Weather | Done. In-memory only (by design); opt-in, explicit clear, guilt-free pause day. Persistence needs a shared-model/data-layer change and "Delete all data"/export integration. |
| B4 co-presence | Done. Local-only simulated presence, no camera/network/account, self-reflective check-ins; a panel Stop control was added during integration so the room can be left without reopening the overflow sheet. |
| B5 First Tiny Step | Done. Reuses the existing stuck-nudge AI call with a deterministic fallback; gentle 10/20/30 s starter. |

### Deviations from the plan
- Feature #5 in the report (Live Activity / lock-screen next step) was already shipped — the plan switched to First Tiny Step, the strongest remaining community signal.
- `HomeViewModel` gained a defaulted nullable `rationale` parameter but no binding was added (no implementation exists).
- Brain Weather state is deliberately in-memory; persistence is a follow-up that must touch shared models and the data layer.

### Verification evidence
- Unit tests: feature 207, data 35, platform 60, ai/core 136, ai/provider-local 89 = **527 passed, 0 failed**.
- iOS Kotlin compile: `:platform:compileKotlinIosArm64`, `:feature:compileKotlinIosArm64`, `:shared:compileKotlinIosArm64` all pass. (Fixed Kotlin/Native `SFSpeechRecognizerAuthorizationStatus` enum access and the `object` named argument.)
- Android: `:androidApp:assembleDebug` + `assembleRelease` pass; `check-privacy: OK` (11 permissions incl. RECORD_AUDIO); `check-16kb: OK`.
- E2E on the real Pixel 6a: **14 files / 30 tests passed**, including the 4 new suites and the core-loop regression guard. `npm run typecheck` clean.
- Not run: iOS simulator/device E2E (no iPhone run this wave), full-app UI review at 200% font scale.
