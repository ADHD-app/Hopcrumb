# Routines and repeats: build plan (v2 feature 5)

Source: `ADHD-app-v2-plan.md` §6 (owner's planning repo). Branch: `feature/routines`, cut from `feature/widgets`.
Commits are prefixed `routines:`.

Every v1 rule still applies, and **routines and repeats are free** (AC-V2-5-1). Never "missed", no streaks, no counts
of past gaps (AC-V2-5-3). No new permission; reminders reuse the existing exact-alarm / local-notification plumbing.

## 1. What the user gets

1. **Repeat any task**: Task detail → **Repeat…**: every day, weekdays, chosen days, every 1–4 weeks; optional reminder
   time; optional auto-advance. "Stop repeating" keeps what exists.
2. **Fresh copies**: each due day gets a new task with the routine's steps reset. A copy that was not done simply rests.
3. **Routine mode** in Focus: steps flow with their timers; with auto-advance on, "Next step in 3…" then the next step
   (Wait cancels). "Done around" comes from feature 2.
4. **Routine reminder**: "Morning" at 7:30 on its days; **Start** opens Focus on today's copy.
5. **Starter routines** (free): Morning, Leaving the house, Evening wind-down, Weekly reset, on the new **Routines**
   screen (Home top bar).
6. **Home**: "Today's routines" above Ready, only on days one is due; one quiet line once all are done.

## 2. Decisions (and deviations from the v2 plan)

| # | Decision | Why |
|---|---|---|
| R1 | The routine **keeps its own copy** of title, notes and steps (`routine.steps_json`), not a hidden template task. The v2 plan said `templateTaskId`. | No invisible task rows to filter out of Home, export, search and "Delete all"; editing the routine never touches a real task. |
| R2 | A date is the **local date** as days since 1970-01-01 (`LocalTimeCalculator.epochDay`, derived from `minuteOfDay`, so every implementation agrees). `RecurrenceRule(days bitmask, everyWeeks 1–4, startDay)` is pure. One occurrence per routine and date: `SpawnDueOccurrences` is one Koin instance with a lock and checks inside a transaction, and a **unique index** `(routine_id, occurrence_day)` backs it. Only today is ever created: no backlog after days away (AC-V2-5-2). | Time zones, DST and travel reduce to "which local date is it"; idempotent on app open, Home, a reminder, after a reboot or a time change. |
| R3 | **Repeat…** turns the task itself into today's occurrence (no duplicate today). Saving again from any occurrence updates the rule **and copies that task's title and steps** into the routine (future copies only, R4). | One place to edit; "this is how it repeats" is what users see. |
| R4 | Spawning runs on **app open**, when **Home shows**, and when a **routine reminder** fires or is opened. No midnight alarm. | Occurrences only matter when someone looks (Home, widget refresh, a reminder); an extra daily alarm adds wake-ups for nothing. |
| R5 | A routine reminder is one reminder row `routine-<id>` (kind `ROUTINE`) at the next due day's time; quiet hours do not move it (a hand-picked time, like the daily check-in). Android: at fire time today's copy is made and the notification shows "Morning · First: Drink a glass of water" with **Start**. iOS: the notification is fixed when scheduled, so the copy is made when it is opened. **No Later** on routine reminders (a swipe plans the next one). The v2 plan said the 3-snooze rule applies. | A routine time is a choice, not a nudge to postpone; iOS cannot run code at fire time. |
| R6 | Starter routines live in `:core:domain` (`StarterRoutines`), English source copy that becomes user data like the built-in templates. Added from the **Routines** screen. Plus routine packs wait for Plus in the build. | Same model as templates. |
| R7 | Home: today's open occurrences in "Today's routines" (the one in progress may be Now instead); an occurrence of an earlier day that was not done goes to **Resting at once**, with no count. Done occurrences join Done as usual. | Forgiving by design (AC-V2-5-3). |
| R8 | Room **v1 → v2** migration: table `routine`; `task.routine_id`, `task.occurrence_day` (no foreign key: routines are never deleted); unique index. Tested by building a v1 database from `schemas/…/1.json`, seeding it, and opening it as v2 (AC-V2-5-5). | Room's migration helper is not in this build; the exported v1 schema is the source of truth. |
| R9 | Export `schemaVersion` **2** adds `routines` and the task occurrence fields. Import accepts 1 and 2, adds routines by id, and keeps an occurrence link only when that routine and day are free. | Old backups still import; nothing is ever replaced. |
| R10 | Routine mode = Focus on an occurrence; **auto-advance** (default off, AC-V2-5-4) shows "Next step in 3…" with **Wait** after the timer ends, then completes the step. Any other action cancels it. Text only, so reduced motion needs nothing. No session flag is stored: the routine says whether it auto-advances. | No schema change to sessions; one setting per routine. |

## 3. Tests
- `RecurrenceRuleTest`: day of week, weekdays, every 2 weeks, before start, local date across offsets.
- `RoutinesTest` (domain): repeat turns the task into today's copy; next day fresh copy with steps reset; idempotent
  under concurrent runs; no backlog after 5 days; Home sections and resting; done counts; weekdays; edits apply to future
  copies; stop; reminder planning (today vs tomorrow when done); starters.
- `RoutineDataTest`: v1 → v2 migration keeps every row; repository round trip; unique index; export / import v2.
- `RoutinesViewModelTest`: Repeat sheet save + header; at least one day; stop; Home section; Routines screen add/open;
  auto-advance on, off, and Wait.
- Export golden file updated to v2.

## 4. Steps
| # | Step | Est. |
|---|---|---|
| 1 | Domain: rule, model, use cases, starters, Home sections, with tests | done |
| 2 | Data: migration, entity, DAO, repository, export / import v2, with tests | done |
| 3 | UI: Repeat sheet, Routines screen, Home section, Focus auto-advance, with tests | done |
| 4 | Platform: routine reminders (Android + iOS) | done |
| 5 | Device pass (Pixel 6a, iPhone 11), docs | 0.5 d |
| 6 | Plus routine packs (after Plus is in the build) | 1 d |
