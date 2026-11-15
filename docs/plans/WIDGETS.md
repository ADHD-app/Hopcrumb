# Widgets and quick capture: build plan (v2 feature 4)

Source: `ADHD-app-v2-plan.md` §5 (owner's planning repo). Branch: `feature/widgets`, cut from
`feature/focus-companion`. Commits are prefixed `widgets:`.

Every v1 rule still applies. **No new Android permission**; on iOS the App Group is the only new entitlement, and it
waits for the paid Apple Developer account (AC-V2-4-4). Basic widgets, the tile and sharing are free (AC-V2-4-5).

## 1. What ships now, what waits

| Part | Android | iOS |
|---|---|---|
| Next-step widget (small / medium / large) | **Now** (RemoteViews, W8) | **Waits** for the App Group (paid account) |
| 1×1 Dump widget | **Now** | Covered by the Control below |
| Quick Settings tile / Control | **Now** (`TileService`, offered in Settings on 13+) | **Now** (`ControlWidget`, iOS 18+) |
| Siri / Spotlight / Action button | (Assistant reaches the share target) | **Now** (App Shortcuts) |
| Share to Hopcrumb | **Now** (`ACTION_SEND` text/plain) | **Now** ("Add to brain dump" App Intent, usable from the share sheet through Shortcuts); a Share Extension waits for the App Group |
| Plus widget styles, "Today's crumbs" | Later, with Plus in the build | Later |

## 2. Decisions

| # | Decision | Why |
|---|---|---|
| W1 | The widget shows **Home's Now task**, else the first Ready task with a next step (`ObserveNextStep`). Same source as Home, so they never disagree (AC-V2-4-1). | One rule users already see on Home. |
| W2 | Sizes: small = step + "Step 2 of 6" + Start; medium adds the task title and Done; large adds the next three steps, never actionable. Only skipped steps left: Start only (Focus shows the skipped list). Empty: "All clear. Tap to dump what's in your head." | v2 plan §5.1; one step at a time. |
| W3 | Android reads the domain **through Koin** in the widget provider (no JSON snapshot file); a `WidgetRefresher` started in `HopcrumbApplication` redraws placed widgets on every change of the next step. Receivers (lock-screen Done, reminders) start the process the same way, so they refresh it too. The snapshot writer of v1 §4.4 comes with the iOS widget, which needs a file in the App Group. | No file to keep in sync on Android; the iOS need is the only reason for a snapshot. |
| W4 | Brain dump everywhere opens the existing `LaunchTarget.BrainDump` (Brain dump with the keyboard up, AC-F2-5). Android: 1×1 widget and a Quick Settings tile; Settings shows "Brain dump tile" on Android 13+ to call `requestAddTileService`. iOS: `OpenBrainDumpIntent` as an App Shortcut ("Brain dump in Hopcrumb") and a `ControlWidget` button. All run in the app process; none needs the App Group. | Reuses the notification launch path; no new screen. |
| W5 | Shared text **joins the end of the brain-dump draft** (`AddToDumpDraft`) and Brain dump opens with it. It is never sorted on its own (AC-V2-4-3). | The draft already survives process death and is what Brain dump shows. |
| W6 | Widget Done carries the step it showed; `WidgetDone` (a single instance with a lock) completes it only if it is still the task's next TODO step. A running Focus session on that step advances through `FocusRemoteControl` (the lock-screen timer follows); otherwise the step is ticked like on T1 (AC-V2-4-2). | A double tap or a stale widget changes nothing. |
| W8 | Android widgets are **plain `AppWidgetProvider` + RemoteViews**, not Glance: Glance brings WorkManager, whose manifest adds `FOREGROUND_SERVICE` and `WAKE_LOCK` (D-23, AC-V2-4-4; `check-privacy.sh` caught it). Responsive sizes through `RemoteViews(Map<SizeF, RemoteViews>)` on Android 12+. | No new permission, no extra library. |
| W7 | No "done around" time on the widget. | A widget is not redrawn every minute, so a clock time would go stale. |

## 3. Tests
- `QuickCaptureTest` (domain): the widget follows Home's Now task, Ready fallback, empty, only-skipped; Done once on a
  double tap; stale widget; last step finishes the task; running Focus advances; shared text joins the draft and is
  never processed.
- Device: add both widgets and the tile on the Pixel, Done from the widget updates Home; share text from another app;
  iPhone: "Brain dump in Hopcrumb" from Spotlight and the Control Center control.

## 4. Blocked on the owner
- **Paid Apple Developer account** → App Group `group.app.hopcrumb` → iOS next-step widget (small / medium, lock-screen
  accessory honouring "Show the step on the lock screen" with `.privacySensitive()`), widget snapshot writer, optional
  Share Extension.
- **Plus in the build** → widget styles and "Today's crumbs".

## 5. Steps
| # | Step | Est. |
|---|---|---|
| 1 | Domain: `ObserveNextStep`, `WidgetDone`, `AddToDumpDraft`, with tests | done |
| 2 | Android: next-step and Dump widgets, refresher, tile + Settings offer, share target | done |
| 3 | iOS: App Shortcuts, Control, share through Shortcuts | done |
| 4 | Device pass, docs | 0.5 d |
| 5 | iOS widget + snapshot (after the paid account) | 2 d |
