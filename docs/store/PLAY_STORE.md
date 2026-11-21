# Google Play: listing text and Console answers (draft)

Drafted 2026-11-15, before the Play Console account exists. Paste-ready, but **re-read every form's wording at
submission** (plan 11.1 item 5): Google changes the questions, and the answers below describe the build as of today.

The listing follows the plan's wording rules (11.3 privacy claim, 11.4 "say / do not say"). Before you edit it, check
those tables. In particular: no "nothing leaves your phone", no "100% offline", no "No data collected", no health
claims, and never imply every phone gets AI.

**What the build contains today** (the answers depend on it):

| Item | State | Effect on the answers |
|---|---|---|
| Gemini Nano tier (ML Kit GenAI Prompt API) | In the build (`hopcrumb.includeNano=true`, OD-3) | ML Kit sends Google diagnostics and a per-installation ID → must be declared |
| Downloaded helper | In the build. Android release: on-demand Play AI packs (`hopcrumb.modelDelivery=aipack`, `21bec41`); iOS and debug: HTTP from R2 | Downloaded through Google Play only when the user asks for the helper; no ID of ours in the request |
| Play Billing (Plus) | **Not built yet.** Library pinned (9.1.0), no code | Plus is left out of the listing until it ships |
| Voice brain dump (Dictate) | **Shipped** (`443aad1`). On-device recognition only: Android gates on `isOnDeviceRecognitionAvailable()` (API 33+), iOS sets `requiresOnDeviceRecognition`; never a cloud engine | Listing says "type or say" and states voice stays on the phone. `RECORD_AUDIO` is in the manifest, so Data safety must answer the audio question accordingly |
| v2 features (What now, Brain weather, focus companion + room sound, time-blindness aids, routines, widgets, Quick Settings tile, share target, lock-screen timer) | **Shipped**, all on `main` since `f55c1ee` | Described in the listing; Android widgets and tile only |
| Analytics, crash reporting, ads, accounts | None (`scripts/check-privacy.sh` enforces it) | Nothing to declare |

---

## 1. Store listing

### App name (30)

```
Hopcrumb: ADHD Task Planner
```

27/30. Plan 0.5 keeps `Hopcrumb: ADHD Task Breakdown` (29/30) as the A/B variant for a store listing experiment.

### Short description (80)

```
Break down tasks into micro steps and start with a visual focus timer. Offline.
```

79/80, from plan 0.5. "Offline" is accurate for the core loop (templates, timer, all your data), which works with no
network at all. It is not a claim that the app never connects.

### Full description (4000)

```
Stuck on a task you can't seem to start? Hopcrumb breaks it into tiny steps, so the first one is small enough to just do.

Built for people who get stuck starting tasks, and made with ADHD brains in mind.

HOW IT WORKS
• Brain dump: type or say everything on your mind. Hopcrumb splits it into separate tasks.
• Break it down: each task becomes a short list of small, concrete steps with time estimates.
• Make it smaller: a step still too big? One tap splits it again.
• Focus: work one step at a time with a visual timer. It keeps running on the lock screen and in a notification.
• I'm stuck: get an even tinier first step and a gentle 10, 20 or 30 second starter.
• Done: tick off steps as you go and enjoy a small celebration when the task is finished.

HELP FOR HARD DAYS
• What now: can't decide where to begin? Hopcrumb suggests one good place to start, plus a smaller plan for low days.
• Brain weather: say how your energy and mood feel today, and the plan fits your day. Need a break? Take a guilt-free pause day.
• Focus companion: the little bird works beside you while you focus, with gentle check-ins and optional room sounds.
• Time you can see: "done around 4:35" on tasks and in Focus, and estimates that learn from how long your steps really take.

ROUTINES AND QUICK CAPTURE
• Repeat any task every day, on weekdays or on days you choose. Starter routines for mornings, leaving the house, winding down and a weekly reset.
• Home screen widgets show your next step. A one-tap dump widget, a Quick Settings tile and Share to Hopcrumb catch a thought before it's gone.

STEPS ON EVERY PHONE
• On supported phones, on-device AI writes the steps on your phone.
• On phones with enough memory, you can choose to download a free helper model (shown with its size first) that writes steps on the phone, with no account.
• On every other phone, 16 ready-made templates and your own steps work straight away. You can always edit, reorder or write steps yourself.

GENTLE BY DESIGN
• No streaks, no guilt, no nagging.
• Optional reminders and a daily check-in at a time you choose, with quiet hours.
• Light and dark themes, large text support and screen reader labels.

YOUR TASKS STAY ON YOUR PHONE
No account. No cloud. No ads.
Everything you type or say is stored and processed on your phone. Your tasks, steps and brain dumps are never uploaded. Voice brain dump uses only your phone's on-device speech recognition (available on many phones with Android 13 or newer), and Hopcrumb never sends your voice to a cloud service. Hopcrumb has no accounts and no servers that receive anything you write, and no analytics or crash-reporting code of our own.
The network is used only when you choose to download the optional helper (delivered by Google Play), and by Google's ML Kit on phones with a built-in AI model, which sends Google technical measurements about how the feature performs. It does not send what you write.
Export everything as JSON or Markdown at any time, free, and import a JSON export on a new phone.

PLEASE NOTE
Hopcrumb is a productivity tool. It is not a medical device. It does not diagnose, treat, cure or prevent ADHD or any other condition, and it does not replace care from a qualified professional. Steps and time estimates are written automatically on your phone and can be wrong. Use your own judgment. If you are in crisis, contact your local emergency services.
```

3,403 / 4,000 characters. Entered in the Play Console on 2026-11-21 (default listing, en-US, saved as draft). Each part
was checked against the plan's rules and the code on `main` (`f55c1ee`):

- **"On-device AI on supported phones"** (11.4) instead of naming Gemini Nano.
- **"Breaks it into tiny steps"** leads the description (11.1 item 18).
- **"Never uploaded"** is limited to what the user writes or says. Network use is listed (11.3 Android full statement,
  item 3 kept because the Nano tier ships). The helper line says Google Play delivers it (Play AI packs).
- **Voice:** "type or say" plus an explicit on-device-only sentence, because dictation never uses a cloud recognizer
  (`AndroidSpeechToText`, `IosSpeechToText`). It is not on every phone, hence "available on many phones with
  Android 13 or newer".
- **v2 features** use the app's own names (What now, Brain weather, starter routines from `StarterRoutines.kt`).
  Co-presence ("Focus together") is folded into "Focus companion" and not described as real people.
- **Disclaimer:** the full text from 11.4, as AC-F13-5 requires in the listing.
- **Not mentioned:** Plus (not built), exact model sizes (the app shows the size before downloading), iOS-only parts.

### Release notes for the first version (500)

```
First release. Brain dump, tiny steps, a visual focus timer, gentle reminders and free export. Your tasks stay on your phone.
```

### Graphics (uploaded 2026-11-21)

Made with the app-store-screenshots editor, style "Paper Sticker" (option 3), from real Pixel 6a captures of `main`.
The editor projects and exports live in the git-ignored `store-screenshots/` folder (`final/` holds the uploaded files).

| Asset | Spec | Uploaded |
|---|---|---|
| App icon | 512 × 512 PNG | `branding/logo/png/play-store-icon-512.png` |
| Feature graphic | 1024 × 500 PNG | Butter paper, icon, "Break big tasks into tiny steps." and the bird on crumb stairs |
| Phone screenshots | 8 × 1080 × 1920 PNG | 1 Big tasks, tiny steps · 2 From mess to a list (shows Dictate) · 3 A timer you can see · 4 Stuck? Make it smaller · 5 Can't decide? We'll pick · 6 Plans that fit today's brain · 7 Every step counts · 8 Made for ADHD brains (exact privacy line). Steps shown are template-written and no slide calls them AI |

---

## 2. Data safety form

### Overview answers

| Question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **Yes** | ML Kit GenAI (in the build) collects diagnostics and a per-installation identifier |
| Is all of the user data collected by your app encrypted in transit? | **Yes** | ML Kit: "encrypts the data in transit using HTTPS" (ML Kit data-disclosure page). The model download is HTTPS-only (`androidApp/build.gradle.kts` refuses any other URL) |
| Which ways can users request that their data is deleted? | **No deletion mechanism** (do not tick a box) | We hold no user data: tasks live only on the phone ("Delete all my data" removes them, but that is not collected data). The ML Kit telemetry is held by Google, and we cannot delete it |

### Data types

Declare **only** these. Source: Google's [ML Kit Android data disclosure](https://developers.google.com/ml-kit/android-data-disclosure)
(last updated 2025-05-14). The GenAI APIs, including `com.google.mlkit:genai-prompt`, collect: device information,
app package and version, user, device or other identifiers, per-installation identifiers, performance metrics such as
latency, API configuration, input and output size, feature version, event type, error codes and configured languages.
All of it is used "for diagnostics and usage analytics" and not transferred to third parties.

| Category → type | Collected | Shared | Ephemeral | Required or optional | Purpose |
|---|---|---|---|---|---|
| App info and performance → **Diagnostics** | Yes | No | No | Required | Analytics |
| App info and performance → **Other app performance data** | Yes | No | No | Required | Analytics |
| Device or other IDs → **Device or other IDs** | Yes | No | No | Required | Analytics |
| App activity → **App interactions** | Yes (conservative) | No | No | Required | Analytics |

How each answer was reached:

- **Shared: No.**
  - Google processes the data as ML Kit's provider, on our behalf. Play counts a transfer to a service provider as
    not sharing.
  - ML Kit also states that it does not pass the data to third parties.
- **Required.**
  - Play allows "optional" only if all users can opt out.
  - Users can set AI to Off, but there is no ML Kit-specific opt-out, so "required" is the safe answer.
- **App interactions (conservative).**
  - ML Kit's "event type" covers feature initialisations, model downloads, detections and resource releases, used for
    usage analytics. That is close to Play's "how a user interacts with the app".
  - Declaring it costs little. Leaving it out risks an under-declaration finding.
  - Drop it only if Google's guidance at submission clearly says GenAI events are not interactions.

### Do NOT declare (and why)

| Data | Reason |
|---|---|
| Tasks, steps, brain dumps, notes ("Other user-generated content") | Stored and processed on the phone only. Play: data "only processed locally on the user's device" is not collected. The on-device model never receives it off the phone |
| Purchase history / payment info [if Plus ships] | Play: a payment service such as Google Play's billing system that collects payment data under its own terms, which the app never accesses, need not be declared. Hopcrumb keeps the Plus entitlement in a local cache and sends it nowhere. Re-check the wording: Google says to "still consider" purchase history; we never transmit it |
| IP address (model download) | The download request carries no identifier (privacy blocker 4). We neither use the IP nor receive the host's logs. Keep R2 access logging off. Play asks you to disclose IP use "based on your particular usage"; we have none. The privacy policy still says the file host can see the IP address (11.3) |
| Crash logs | No crash reporter. Android's own vitals are collected by Google Play, not by the app |
| Location, contacts, photos, audio, files, health and fitness, messages, web browsing, personal info | Never accessed. Export and import use the system file picker (one file the user chooses; no storage permission) |

**If the Nano tier is dropped** (`-Phopcrumb.includeNano=false`): every row above disappears. The overview answer
becomes "No", and the listing may then say "No data collected" (plan 11.1 item 5, 11.3). Re-check Play Billing
before using that claim.

### Unverified points: check at submission

1. Whether Play's form now has a GenAI or ML Kit specific note (plan question 26).
2. How Play treats a download host's IP logs (question 48).
3. Whether Play Billing needs any declaration (question 77).

Record what you find in this file, next to the answer it changes.

---

## 3. Other Console declarations

| Form | Answer | Source |
|---|---|---|
| **App category** | Application → **Productivity** | OD-5 |
| **Tags** | Productivity, To-do list, Planner (pick from Play's list) | |
| **Privacy policy URL** | The hosted page with the full 11.3 statement (Android variant, with the download-server and ML Kit lines) and the 11.4 disclaimer | 11.1 item 6. Hosting is pending |
| **App access** | "All functionality is available without special access" (no login) | |
| **Ads** | "No, my app does not contain ads" | |
| **Content rating (IARC)** | Category: **Utility, Productivity, Communication or Other**. Answer "No" to violence, sexuality, language, controlled substances and gambling. Users interacting or exchanging content: **No** (nothing is shared between users). Shares user location: No. Digital purchases: [Yes, if Plus ships]. Expected outcome: Everyone / PEGI 3; the actual rating comes from IARC | 11.1 item 8 |
| **Target audience and content** | **18 and over only.** Appeals to children: No | 11.1 item 8, ML Kit GenAI terms, OD-4 |
| **News app** | No | |
| **Health apps** | "My app doesn't provide any health features". If review disagrees, switch to "Stress Management, Relaxation, Mental Acuity", never a Medical option | OD-5 |
| **Government app / financial features** | No / "My app doesn't provide any financial features" | |
| **Data deletion (account)** | Not applicable: no accounts | 11.2 item 8 |
| **Exact alarm** (if the Console asks) | Core function: a user-started focus timer that must end on time, plus reminders the user sets. `SCHEDULE_EXACT_ALARM` only, never `USE_EXACT_ALARM` | 11.1 item 9 |
| **Foreground service** | `FOREGROUND_SERVICE_DATA_SYNC` comes from Google's asset-delivery library (Play AI packs), for Play's own `ExtractionForegroundService`, which ships disabled and only the Play Store enables. If the Console asks: task **"User-initiated download of the optional on-device helper model (Play AI pack)"**; the user taps Download on the helper card; impact if deferred: the helper model would not finish unpacking. Our own code starts no foreground service (D-23 holds for app code; owner decision 2026-11-21) | 11.1 item 10 |
| **Store listing contact** | A support email address (needed). Website: optional. Phone: optional (personal account) | OD-7 |

## 4. Review notes (if Play asks for testing instructions)

```
No login is needed. All task text is stored and processed on the device. The optional "downloaded helper" is a model data file (no code) fetched over HTTPS after the user agrees in Settings → AI and steps; its size is shown first and the app works fully without it. On phones with Gemini Nano, steps are written on the device through ML Kit GenAI. Hopcrumb is a productivity tool and gives no medical advice.
```
