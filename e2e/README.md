# Hopcrumb end-to-end tests

Locator-based tests of the NONE-tier core loop, run with [e2e](https://e2e.com) and
[agent-device](https://github.com/callstack/agent-device) on Android and iOS. They find every control by its
Compose test tag (`docs/test-tags.md`): a resource id on Android, an accessibility identifier on iOS. No test calls
`agent.*`, so no model, API key or login is needed.

| File | Covers |
| --- | --- |
| `tests/smoke.e2e.ts` | App launches on Home once onboarding is done |
| `tests/onboarding.e2e.ts` | Welcome → How it works → Brain dump; a relaunch skips onboarding |
| `tests/fast-path.e2e.ts` | One-line dump → template steps → Focus → Done on every step → Done moment → "1 done today"; "Save as one task" → template suggestion → Use this template |
| `tests/split-review.e2e.ts` | Multi-task dump → Review rows → edit, delete + undo, delete → Save → Home "To break down" |
| `tests/own-steps.e2e.ts` | "Write my own steps": add 3, estimates, delete + undo, check one off, total follows |
| `tests/focus-controls.e2e.ts` | Pause/resume, +2/+5, Skip moves the step to the end, "I'm stuck" nudge, leaving Focus keeps progress |
| `tests/draft.e2e.ts` | Dump draft survives the app being killed; Home "Unfinished dump" restores it |
| `tests/safety.e2e.ts` | A crisis phrase shows the support card (X1) with crisis resources; Continue carries on |
| `tests/settings.e2e.ts` | Dark theme, Your data numbers, Delete all data (two confirms) → Welcome |
| `tests/voice-dump.e2e.ts` | Dictate button/status/stop/transcript on D1, with graceful degradation when STT/mic is unavailable (`voice`) |
| `tests/whatnow-brainweather.e2e.ts` | What now card (ideal/baseline/reason/refresh) and Brain Weather sheet (energy/mood/save/clear/pause-day) (`planning`) |
| `tests/presence-tinystep.e2e.ts` | Co-presence focus room opt-in/intention/start/stop/salience and First Tiny Step in the Stuck sheet (`companion`) |
| `tests/regression-core-loop.e2e.ts` | Compact guard: onboarding → dump → split → review → task → focus pause/resume/done → done moment (`regression`) |

Every test starts from an app with no data (`freshStart` in `tests/support/app.ts`): `app.clearState()` on an Android
phone or iOS simulator (`pm clear app.hopcrumb.debug`, a wiped app container), a reinstall on an iPhone.

## Setup (once)

```bash
cd e2e
npm ci
npx e2e doctor          # checks agent-device, the SDKs, the devices and that the app is installed
```

Node 22.22.3+ or 24.8+. Android needs `adb` (platform-tools) and a phone with USB debugging; iOS needs Xcode 26 with the iOS 26.5
simulator runtime.

## Android (USB phone, the default)

Turn on USB debugging (Settings → About phone → tap Build number 7 times; Developer options → USB debugging),
plug the phone in and accept the prompt. `adb devices` lists it as `device`.

```bash
adb devices                                                        # e.g. 2B171JEGR11436  device
ANDROID_SERIAL=<serial> ./gradlew :androidApp:installDebug         # from the repo root: installs app.hopcrumb.debug
cd e2e
npx agent-device devices --platform android                        # the phone's name, e.g. "Pixel 6a"
E2E_ANDROID_DEVICE="Pixel 6a" npm run test:e2e:android
```

Each test clears only `app.hopcrumb.debug` (`pm clear`); nothing else on the phone is touched. Set
`E2E_ANDROID_RELEASE=1` to test a release build (`app.hopcrumb`). An emulator works the same way
(`E2E_ANDROID_DEVICE=emulator-5554`), but the suite is run on a real phone.

## Simulator (iOS)

```bash
# Create the simulator once (iPhone 17, iOS 26.5):
xcrun simctl create "Hopcrumb iPhone 17" com.apple.CoreSimulator.SimDeviceType.iPhone-17 \
  com.apple.CoreSimulator.SimRuntime.iOS-26-5
xcrun simctl boot "Hopcrumb iPhone 17"

# From the repo root: build and install.
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -destination 'platform=iOS Simulator,name=Hopcrumb iPhone 17' -derivedDataPath build/ios-dd build
xcrun simctl install "Hopcrumb iPhone 17" build/ios-dd/Build/Products/Debug-iphonesimulator/iosApp.app   # app.hopcrumb.debug

cd e2e
E2E_IOS_DEVICE="Hopcrumb iPhone 17" npm run test:e2e:ios
```

The `ios` target defaults to the simulator named `Hopcrumb iPhone 17`. Keep `E2E_IOS_DEVICE` pointed at a
simulator whenever an iPhone is paired with the Mac: agent-device counts a connected phone as a booted device.

## Real devices

### Android phone

See "Android (USB phone, the default)" above.

### iPhone

1. Pair and trust the iPhone in Xcode (Window → Devices and Simulators), unlock it, turn on
   Settings → Privacy & Security → Developer Mode, reboot.
2. agent-device builds and signs its XCTest runner onto the phone. Pick your Apple team id and a unique runner id
   the team's provisioning allows (with `<id>.uitests`), then restart the agent-device daemon so it picks them up:

```bash
export AGENT_DEVICE_IOS_TEAM_ID=AF97PVM7U3      # the personal team only
export AGENT_DEVICE_IOS_BUNDLE_ID=app.hopcrumb.e2erunner
cd e2e && npx agent-device daemon stop
```

   A free (personal) team allows only 3 sideloaded apps on a phone at once, and the agent-device runner is one of
   them. Hopcrumb plus the runner need 2 free slots; delete older free-profile apps from the phone first if
   `devicectl` reports "maximum number of installed apps using a free developer profile". The first launch of a
   free-team app also needs Settings → General → VPN & Device Management → the developer → Trust.

3. Build a signed device build of the app (not the simulator `.app`):

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'generic/platform=iOS' -derivedDataPath build/ios-device \
  -allowProvisioningUpdates DEVELOPMENT_TEAM=AF97PVM7U3 build
```

4. Run against the phone by name. A phone cannot clear one app's data, so `E2E_REAL_DEVICE=1` makes every test
   reinstall the build from `E2E_IOS_APP` instead:

```bash
npx --prefix e2e agent-device devices --platform ios       # the phone's name as agent-device lists it
cd e2e
E2E_IOS_DEVICE="<iPhone name>" E2E_REAL_DEVICE=1 \
E2E_IOS_APP=../build/ios-device/Build/Products/Debug-iphoneos/iosApp.app \
  npm run test:e2e:ios
```

The first run builds the runner and takes several minutes. `npx agent-device help physical-device` covers signing
problems. On a phone, `device.setAppearance`, permissions and the clipboard are simulator-only; no test here uses
them.

## Running and debugging

```bash
npx e2e run tests/focus-controls.e2e.ts:48 --target android --retries 0 --action-timeout 10000   # one test
npm run test:e2e:smoke                                                                               # smoke tag
```

A failure prints the failing line, the expected and observed values and a trace page
(`.e2e/results/<test>/trace.md`) with every step and the screen at failure, one node per line with its test id.
`.e2e/` is output and is git-ignored.

### The lock-screen test (Android only)

`tests/focus-lock-screen.e2e.ts` checks the Focus Live Update from outside the app: it opens the notification shade
with `adb shell cmd statusbar expand-notifications` and taps **+5 min** with `adb shell input tap`, because the engine
refuses taps that leave the app under test. It needs `adb` on the PATH and touches nothing but the shade. iOS has no
equivalent (the lock screen is out of reach); the Live Activity is checked by hand (`docs/spikes/RESULTS.md`).

### Locator notes

- Compose exposes a tagged container and the text inside it as separate nodes, so a tagged button's label or a
  section header's trailing text is matched with `getByText(...)`, not `toContainText` on the tag.
- A step row's "Step n. text" and the timer's "n of m minutes left" are accessible names
  (`getByRole('group' | 'button', name)`).
- Popups (menus, dialogs) are separate windows on Android: they carry `exposeTestTagsInWindow()` so their tags
  show up as resource ids.

## Research-driven v2 suites

Four suites cover the five new features. They live in `tests/**/*.e2e.ts`, so the config glob picks them up with no
config or package-script changes. Each suite declares its own tag in the test file:

| Tag | File | Feature |
| --- | --- | --- |
| `voice` | `tests/voice-dump.e2e.ts` | Voice brain dump |
| `planning` | `tests/whatnow-brainweather.e2e.ts` | "What now?" + Brain Weather |
| `companion` | `tests/presence-tinystep.e2e.ts` | Co-presence focus room + First Tiny Step |
| `regression` | `tests/regression-core-loop.e2e.ts` | End-to-end core-loop guard |

Run one tag (or combine with existing tags such as `smoke` / `core-loop`):

```bash
npx e2e run --tag voice
npx e2e run --tag planning
npx e2e run --tag companion
npx e2e run --tag regression
```

### Agreed test-tag contract for the new features

These are the stable Compose test tags the feature agents add; the suites above locate elements only by these tags
(or by the existing tags they extend). Any rename must be coordinated with these suites.

- **Voice brain dump (D1):** `voice_dump_button`, `voice_dump_status`, `voice_dump_stop_button`, `voice_dump_transcript`.
  Tapping Dictate shows a recording status; stopping inserts the transcript into the existing `dump_text_field`.
- **"What now?" (H1):** `home_whatnow_card`, `home_whatnow_ideal`, `home_whatnow_baseline`, `home_whatnow_reason`,
  `home_whatnow_refresh`.
- **Brain Weather (H1):** `home_brainweather_button`, `brainweather_sheet`, `brainweather_energy_low`,
  `brainweather_energy_medium`, `brainweather_energy_high`, `brainweather_mood_hazy`, `brainweather_mood_okay`,
  `brainweather_mood_bright`, `brainweather_save`, `brainweather_clear`, `brainweather_pause_day`.
- **Co-presence focus room:** `focus_presence_button`, `focus_presence_sheet`, `focus_presence_intention_field`,
  `focus_presence_start`, `focus_presence_stop`, `focus_presence_salience_quiet`, `focus_presence_salience_gentle`,
  `focus_presence_salience_noticeable`, `focus_presence_panel`.
- **First Tiny Step (Stuck sheet):** `stuck_tiny_step_text`, `stuck_starter_button`, `stuck_starter_timer`. Existing
  stuck tags (`stuck_sheet`, `stuck_nudge_text`, `stuck_make_smaller_button`, `stuck_two_minutes_button`,
  `stuck_skip_button`, `stuck_sheet_close_button`) must keep working.

### Hardware / permission resilience

E2E cannot grant real microphone access or drive on-device speech-to-text, and simulators/emulators have no mic. The
`voice` suite never asserts actual transcription: it checks the button/status/stop flow and asserts that the app
*degrades gracefully* (the dump screen and `dump_text_field` stay usable) when STT is unavailable. Device execution
of all four suites is pending orchestrator integration.
