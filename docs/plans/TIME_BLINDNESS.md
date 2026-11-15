# Time-blindness aids: build plan (v2 feature 2)

Source: `ADHD-app-v2-plan.md` §3 (owner's planning repo). Branch: `feature/time-blindness`, cut from
`feature/focus-lock-screen` because the lock-screen line (§4.6) builds on feature 1. Commits are prefixed `timing:`.

Every v1 rule still applies: no analytics, nothing leaves the phone, calm copy, never red, never "late" or "behind",
no comparison between days. Free (no Plus gate).

## 1. What the user gets

1. **"Done around …"**: Task detail header, Focus, and the Home Now card show "About 25 min · done around 4:35".
2. **Estimates that learn**: once Hopcrumb has seen enough of your real step times, each step's time chip shows the
   adjusted value with a small "≈ you" marker, the Focus timer uses it, and totals add it up.
3. **See time passing**: a thin time-left bar on Home rows, optional halfway and "2 minutes left" haptic cues in Focus,
   and one honest line on the Done moment.
4. **Lock screen**: the feature-1 Live Update / Live Activity shows "Done around 4:35" when "Show the step" is on.

## 2. What already exists

- `Step.estimateMin` (1..180, nullable) and `Step.source` (`AI_PLATFORM`, `AI_LOCAL`, `TEMPLATE`, `MANUAL`).
- Every Focus run writes a `StepRun` (`step_run` table): `plannedSec` at open, `activeSec` (time the timer ran),
  `outcome`. A step resumed after "End for now" has several runs; `closeCurrentRun` already splits `activeSec` so
  the runs of one step add up to its real time.
- `LocalTimeCalculator` port (minute of day, start of day). The app formats clock times as 24-hour "HH:mm" today.
- Home already shows "about 15 min left" (sum of the estimates of steps not done).

## 3. Decisions (and deviations from the v2 plan)

| # | Decision | Why |
|---|---|---|
| D1 | A **sample** is one step that is `DONE`, has an estimate, and has at least one run with outcome `DONE`. Its real time is the **sum of `activeSec` over all its runs**; its guess is `estimateMin × 60` (the number the user saw). The v2 plan says `activeSec / plannedSec`. | `plannedSec` is the clamped timer (2..60, 5 min with no estimate) and later runs carry +2/+5 changes, so it is not the guess. Steps without an estimate are not guesses at all, so they are left out. |
| D2 | Samples under **20 s** of real time are ignored. | "I already did this" taps (Done within seconds) would drag the factor to the 0.5 floor. |
| D3 | The factor is the **median ratio of the last 30 samples per source group** (AI = both AI tiers, Template, Own), clamped 0.5–3.0, gated at **8 samples**. A group under 8 falls back to the factor over the last 30 samples of all groups (also gated at 8). | Matches the plan's per-source rule and gives a useful number sooner for people who mostly use one source. |
| D4 | **No DataStore cache.** Factors are computed from a Room flow (one grouped query, ≤ 200 rows). "Reset my timing" stores `timingResetAt`; samples that ended before it are ignored. | Always fresh, nothing to keep in sync, and the reset is one value. The v2 plan suggested caching in DataStore. |
| D5 | Adjusted minutes are rounded: under 10 → nearest minute; 10 and over → nearest 5; never below 1 or above 180. The marker shows only when the adjusted value differs from the guess. | "≈ 13 min" looks falsely exact. |
| D6 | The **Focus timer uses the adjusted estimate** (still clamped 2..60). | The chip says "≈ 15 min"; a 10:00 timer next to it would be confusing. Samples compare against the raw guess (D1), so a longer timer does not feed back into the guess. |
| D7 | The finish time shows only when the remaining time is known and **under 8 hours**; past local midnight it reads "done around 0:15 tomorrow". 12/24-hour follows the phone (new `LocalTimeCalculator.is24HourClock()`). | Long totals make a clock time meaningless; the phone's own clock setting decides the format. |
| D8 | Remaining time = adjusted estimates of the steps not done; a step **without** an estimate counts as 5 min (the timer default) **only if at least one step has an estimate**; with no estimates at all, nothing shows. In Focus the current step counts as its live timer (0 once in overtime). | Matches what the timer will actually do. |
| D9 | **Time cues** (halfway, 2 minutes left) are one soft haptic each, **in the foreground Focus screen only**, default off. Halfway only when the step is ≥ 6 min; "2 minutes left" only when ≥ 4 min. No tick sound in v2.0. | Background cues would need extra alarms; the lock-screen countdown covers the background. The sound budget is still an owner decision. |
| D10 | The settings go in a new **"Time"** section of the existing **S4 "Appearance and focus"** screen, under its Focus switches: "Use my real times for estimates" (default on), "Time cues" (default off) and "Reset my timing". | S4 already holds the timer settings and is titled "Appearance and focus"; a separate screen would split them. The v2 plan said "Settings → Focus". |
| D11 | The Done-moment estimate line shows only when a factor exists **and** the task took ≥ 1.25× the sum of its done steps' guesses: "Your guess was 15 min. That's normal. I'll plan bigger next time." This relaxes v1 AC-F7-1 ("no comparison with the estimate") as the v2 plan asks. | One fact plus reassurance, never a score. |

## 4. Design

### 4.1 Shared (`:core:domain`)
- `model/Timing.kt`: `TimingSample(source, estimateMin, activeSec, endedAt)`, `SourceGroup { AI, TEMPLATE, OWN }`,
  `TimingFactors(byGroup: Map<SourceGroup, Double>, overall: Double?)` with `factorFor(source): Double?` and
  `TimingFactors.NONE`.
- `logic/TimingModel`: `factors(samplesNewestFirst): TimingFactors` (D2, D3), `median`.
- `logic/EstimateAdjuster`: `adjust(estimateMin, source, factors): Estimate(minutes, guess, adjusted)` (D5) and
  `remainingMinutes(steps, factors, currentStepId?, currentRemainingSec?)` (D8).
- `logic/FinishTime`: `of(now, remainingMinutes, clock): FinishTime?` → `(minuteOfDay, tomorrow, atMs)` (D7).
- `port`: `TimingRepository.observeSamples(since: EpochMs): Flow<List<TimingSample>>` (data side, D4), and
  `LocalTimeCalculator.is24HourClock(): Boolean = true` (platforms override).
- `usecase/ObserveTiming`: combines samples with `Settings.useRealTimes` / `timingResetAt` →
  `Flow<TimingFactors>`, plus `suspend fun current()`. `ResetTiming` writes `timingResetAt = now`.
- Timer planning: `StartOrResumeFocus`, `FocusResults` (next step) and `MakeStepSmaller` plan the timer with
  `plannedSecFor(adjusted minutes)` (D6).
- `Settings`: `useRealTimes = true`, `timeCues = false`, `timingResetAt: EpochMs? = null`.
- `FocusSurfaceState.finishAtMs` from `FocusSurfaceMapper` (null when the setting hides text or D7 says no).

### 4.2 Data
- `TimingDao` query (no migration, no new table):
  ```sql
  SELECT s.source, s.estimate_min, SUM(r.active_sec) AS active_sec, MAX(r.ended_at) AS ended_at
  FROM step_run r JOIN step s ON s.id = r.step_id
  WHERE s.status = 'DONE' AND s.estimate_min IS NOT NULL AND r.ended_at IS NOT NULL
  GROUP BY r.step_id
  HAVING SUM(r.outcome = 'DONE') > 0 AND MAX(r.ended_at) > :since
  ORDER BY ended_at DESC LIMIT 200
  ```
- DataStore keys for the three settings; "Delete all data" already clears both stores.

### 4.3 UI (`:feature`, `:core:designsystem`)
- `StepRow` time chip: the adjusted minutes and a small "≈ you" marker; spoken "About 15 minutes, from your real
  times". T1's estimate sheet explains: "Steps like this usually take you about 1.5× the first guess. Change it any
  time." and still edits the guess.
- T1 header, F1 under "Step 2 of 6", H1 Now card: "About 25 min · done around 4:35" (`timing_finish_line` tags).
  Recomputed each minute (F1: each second tick already).
- H1 rows with steps: a 4 dp time-left bar, Peach track and Coral fill, fraction = adjusted minutes done / total.
  Decorative (the row already says "about 15 min left").
- F1 time cues (D9) through `Haptics.tick()`.
- C1 line (D11).
- S4 "Time" section (D10): `settings_real_times_switch`, `settings_time_cues_switch`, `settings_reset_timing_button`.

### 4.4 Lock screen (feature-1 tie-in)
- Android: `setSubText("Done around 4:35")` via `DateFormat.getTimeFormat(context)` (follows the phone's 12/24 h).
  Not in the public version.
- iOS: `ContentState.finishAt: Date?`; the secondary line reads "Done around \(finishAt, style: .time)" when the step
  text shows.

## 5. Tests
- `TimingModelTest`: sample gate (7 vs 8), the 20 s floor, median with outliers, clamping both ends, per-group fallback,
  last-30 window, reset cut-off.
- `EstimateAdjusterTest`: rounding (D5), no marker when equal, remaining with missing estimates (D8), Focus overtime.
- `FinishTimeTest`: 12/24 h, midnight rollover ("tomorrow"), the 8 h cap.
- Data: `TimingQueryTest` (multi-run steps summed, skipped/left runs excluded, steps without estimates excluded).
- VM tests: T1 / F1 / H1 show the finish line; "Use my real times" off restores raw estimates at once (AC-V2-2-5);
  F1 cues fire once each and not when off; C1 line rules.
- Screenshot / compose tests for the chip states.
- Platform: Android notification sub-text; iOS `LiveActivityJson` carries `finishAt`.

## 6. Acceptance (from the v2 plan)
- **AC-V2-2-1** Fewer than 8 samples: no "≈ you" marker anywhere, estimates show as typed or generated.
- **AC-V2-2-2** Factor 1.5: a 10-minute step shows "15 min ≈ you", and the task total uses the adjusted values.
- **AC-V2-2-3** The finish time updates within 60 s and is right across midnight and in 12/24 h.
- **AC-V2-2-4** No red, "late", "behind", or comparison between days on any screen.
- **AC-V2-2-5** "Use my real times" off restores plain estimates at once; "Reset my timing" clears the samples.

## 7. Steps
| # | Step | Est. |
|---|---|---|
| 1 | Domain: model, `TimingModel`, `EstimateAdjuster`, `FinishTime`, ports, `ObserveTiming`, settings, timer planning, with tests | 1 d |
| 2 | Data: query, repository, DataStore keys, with tests | 0.5 d |
| 3 | UI: chip, estimate sheet line, finish lines, Home bar, Focus cues, Done line, S4 Time section, with tests | 1.5 d |
| 4 | Platforms: `is24HourClock`, lock-screen line (Android + iOS) | 0.5 d |
| 5 | Device pass (Pixel 6a, iPhone 11), docs, `docs/test-tags.md` | 0.5 d |
