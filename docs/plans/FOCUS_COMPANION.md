# Focus companion: build plan (v2 feature 3)

Source: `ADHD-app-v2-plan.md` §4 (owner's planning repo). Branch: `feature/focus-companion`, cut from
`feature/time-blindness`. Commits are prefixed `companion:`.

Position it as a **"focus companion"** (body-doubling style), never as therapy. Every v1 rule still applies: no
accounts, no network, no analytics, calm copy, never red, no guilt. **No new permission, no background service
(D-23), no network call** (AC-V2-3-1).

## 1. What the user gets

1. **"Work with me"**: a toggle on Focus (and a Settings default). The bird sits in a corner of Focus doing its own
   task (`focus` / `peck` Lottie), or a still pose with reduced motion.
2. **Start together**: on Start, one line from the bird ("I'll start mine too. Just this step, go.").
3. **Gentle check-ins** every 10 min (5 / 10 / 15 / off): a small bubble "Still with it? I'm on my second crumb."
   with **Yes** · **Make it smaller** · **Break**. Break runs a 5-minute break and the bird naps (`sleepy`).
4. **Finish together**: on Done the bird reacts (`celebrate`, ≤ 1.5 s, still with reduced motion) and says "We did 25
   minutes."; "End for now" gets "Good stopping point. I'll be here."
5. **Room sound** (rain, café, brown noise, quiet library), foreground only: Focus overflow → "Room sound", with a
   volume. Four CC0 loops (docs/licences/AMBIENT_SOUNDS.md); the owner chose free sounds on 2026-11-16.
6. **Plus extras** (3 scenes, 4 sounds): later, after Plus exists in the build.

## 2. What already exists

- Lottie files in `core/designsystem/src/commonMain/composeResources/files/mascot/` (`focus`, `peck`, `thinking`,
  `celebrate`, `idle`, `sleepy`, …) and `brand/Mascot.kt` (`Mascot`, `MascotState`, `MascotSwitcher`; `still` follows
  reduced motion). Compottie 2.3.3 (lite) is already a dependency.
- The Focus timer is data (`TimerState`, wall clock), so anything derived from it survives process death.
- "Make it smaller" (`MakeStepSmaller`) and "End for now" (`PauseFocus`) already exist.
- **Not in code yet:** the v1 blocked-tone list (v1 plan §6.5.4: "lazy", "you should have", "stop procrastinating",
  "just do it", "no excuses", "be productive", "it's easy", "motivat", "willpower", "discipline").

## 3. Decisions

| # | Decision | Why |
|---|---|---|
| C1 | Check-in due times are derived, not stored: **elapsed focus time in the session** (sum of the timer's running time across steps, from `StepRun.activeSec` plus the live timer) crossing each multiple of the interval. Paused time does not count; +5 does not move them. | Survives process death with no new state; "stops when Focus pauses" (AC-V2-3-2) for free. |
| C2 | A due check-in waits while the keyboard is open (edit dialog), a sheet is open (I'm stuck), or the Done acknowledgement is playing, and shows right after. One bubble at a time; **Yes** dismisses it until the next interval. | AC-V2-3-2: never interrupts typing. |
| C3 | **Break** is in-app state: a 5-minute break countdown on the Focus screen with the bird asleep; the step timer is paused (`AdjustTimer.Pause`) and resumes when the break ends or the user taps **Back to it**. No alarm or notification for the break. | Keeps D-23 and adds no notification channel; the break only makes sense while looking at the app. |
| C4 | Companion lines live in string resources in small rotating sets (start, check-in, finish, end for now), with the same no-repeat rotation as the done lines. A new `ToneRules` in `:core:domain` holds the v1 blocked list plus "therapy", "treatment", "symptom", "ADHD", "disorder", "cure"; a unit test runs every companion line through it (AC-V2-3-5). | One checked list; ready to reuse for the AI reply validator later. |
| C5 | Settings (S4, a "Companion" section): "Work with me" default (off), check-in interval (5/10/15/off, default 10), "Companion sounds" (off; only the check-in chime, no ambient yet). | Same screen as the other Focus settings. |
| C6 | The panel never covers the step text or the timer: a 72 dp corner tile under the progress row on phones, beside the ring on wide windows. | Focus stays one step at a time. |
| C7 | **Ambient sound ships only when licensed files exist.** The `AmbientSoundPlayer` port and both platform players are built and tested with a short test tone; the picker stays hidden until the owner supplies CC0 or commissioned loops with licences for the Licences screen. | v2 plan §4.2: no unlicensed loops; owner decision (b) is still open. |
| C9 | The Focus "Work with me" toggle **is** the Settings default (one remembered value): switching it in Focus keeps it for next time and survives process death. | One switch, no hidden per-session state; people who turn it on usually want it again. |
| C10 | "Finish together" lives where the user already lands: the Done moment shows "We did 25 minutes." (`done_companion_line`), and "End for now" turns T1's snackbar into "2 steps done. Good stopping point. I'll be here." (shown even with 0 steps). Focus never delays navigation to show a bubble. | Leaving Focus stays instant (AC-F6-10); the line still reaches the user. |
| C11 | The check-in chime is `SoundPlayer.playCheckIn()` (the existing chime at half volume, through the same foreground / ringer / Do Not Disturb / silent-switch rules). The separate `AmbientSoundPlayer` port is built with the loops (step 5), not before. | Nothing ships that has no sound to play; the existing player already meets AC-V2-3-3. |
| C12 | Room sound is its own remembered choice (not tied to "Work with me"): `Settings.ambientSound` / `ambientVolume`, picked in a Focus sheet that plays the choice at once. Loops are 60 s, cross-faded at the seam, normalised to −20 LUFS (default volume 70 %): Opus in OGG on Android (gapless `MediaPlayer` looping), AAC in M4A on iOS. | The owner chose free (CC0) sounds; one predictable loudness across the four. |
| C13 | **Deviation from AC-V2-3-3:** room sound plays in silent mode. iOS uses `.playback` + `.mixWithOthers` (back to `.ambient` when it stops); Android follows the media volume, not the ringer or Do Not Disturb. Chimes still follow silent mode. | On the iPhone 11 with the silent switch on, the `.ambient` loop was silent and the owner could not hear it (2026-11-16). A room sound is chosen on purpose, like music; white-noise apps behave the same way. |
| C8 | Sound focus rules: Android `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, paused on `ON_STOP` and when the ringer mode is not normal or DND is on; iOS `AVAudioSession` category `.ambient` (honours the silent switch), stopped on background. | AC-V2-3-3. |

## 4. Design

### 4.1 Shared (`:core:domain`)
- `Settings`: `companionDefault = false`, `checkInMinutes = 10` (0 = off), `companionSounds = false`.
- `logic/CompanionSchedule`: `focusedSec(session, now)`, `dueCheckIn(focusedSec, intervalMin, lastAnsweredIndex)`.
- `logic/ToneRules`: `violations(text): List<String>`.
- No new use case beyond reusing `AdjustTimer`, `MakeStepSmaller`, `PauseFocus`.

### 4.2 UI (`:feature/focus`, `:core:designsystem`)
- `CompanionUi` in `FocusUiState`: `on`, `bubble` (`Start(lineIndex)`, `CheckIn(lineIndex)`, `Finish(minutes)`,
  `EndForNow`), `breakRemainingSec`, `mascot` (`FOCUS`, `PECK`, `SLEEPY`, `CELEBRATE`).
- Events: `ToggleCompanion`, `CheckInYes`, `CheckInSmaller`, `CheckInBreak`, `EndBreak`, `DismissBubble`.
- `CompanionPanel` composable (mascot tile + `SpeechBubble`), tags `focus_companion_*`.
- `SpeechBubble` in `:core:designsystem` (Cream card, Ink text, tail; no motion with reduced motion).

### 4.3 Platform
- `AmbientSoundPlayer` port (`play(id)`, `stop()`, `setVolume()`): Android `MediaPlayer` + `AudioFocusRequest`;
  iOS `AVAudioPlayer`. Only the "Companion sounds" check-in chime uses it until loops exist (C7).

## 5. Tests
- `CompanionScheduleTest`: due at 10/20 min of focused time; pause does not advance; +5 does not move; resumed
  session after process death keeps the count.
- `ToneRulesTest`: the blocked list, and every companion string resource passes (AC-V2-3-5).
- VM tests: start line on Start; check-in appears at the interval and not while editing or with the stuck sheet open
  (AC-V2-3-2); Yes / Make it smaller / Break; break pauses the timer and resumes it; finish and End-for-now lines;
  rotation never repeats twice in a row.
- Screen tests: each companion state; reduced motion shows `still` mascots (AC-V2-3-4).
- `check-privacy.sh` green (AC-V2-3-1).

## 6. Blocked on the owner
- ~~Ambient loops~~: decided 2026-11-16, free CC0 loops (docs/licences/AMBIENT_SOUNDS.md).
- **Plus extras** need the Plus purchase flow in the build.

## 7. Steps
| # | Step | Est. |
|---|---|---|
| 1 | Domain: settings, `CompanionSchedule`, `ToneRules`, with tests | 0.5 d |
| 2 | UI: `CompanionUi`, panel, bubble, check-ins, break, start/finish lines, settings, with tests | 3 d |
| 3 | Platform: check-in chime through `SoundPlayer` (C11) | done in step 2 |
| 4 | Device pass (Pixel 6a, iPhone 11), docs, test tags | 0.5 d |
| 5 | Room sound: CC0 loops, `AmbientSoundPlayer` (Android `MediaPlayer` + audio focus, iOS `AVAudioPlayer` `.ambient`), picker, Licences entries | done |
