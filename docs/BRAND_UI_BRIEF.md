# Brand + UI redesign brief (2026-11-13)

Owner request: "use the contents of `branding/` and brand the project, improve UI design, add animations, proper color theme,
clear onboarding with cool animations and transitions, make the app flashy".

Read first: `branding/BRAND-GUIDE.md`, `branding/mascot/README.md` (§3 rules for the mascot in the app), `docs/AGENT_BRIEF.md`
(ground rules, still apply), `docs/test-tags.md`.

## What "flashy" means here
Rich and alive, but still Hopcrumb: warm, kind, a little playful, never childish or hype-y (brand guide "Voice").
- Bold use of the brand palette: Coral hero buttons, Butter crumbs/badges, soft Peach→Cream gradient headers, Ink dark theme.
- The mascot bird on the screens the README §1 table names (Welcome hop/wave, empty Home idle/sleepy, thinking while
  steps are written, celebrate on step done and on the Done moment, peck on "make smaller", loader).
- Springy, quick motion: staggered list entrances, press-scale on buttons and cards, animated content swaps
  (`AnimatedContent`, `animateContentSize`), confetti on Done, a gradient timer ring, shared-axis screen transitions.
- Cards: white (`extendedColors.card`) on Cream with a hairline `cardBorder`, 16–28 dp corners, at most the brand shadow.

## Hard rules (do not break)
1. **Every existing test tag stays**, on an element with the same role (a tap target stays tappable, a text tag stays
   on the text). Never remove `screenRoot(...)`/`exposeTestTagsInWindow()`. e2e: `e2e/tests/*.e2e.ts`.
2. **Do not change user-visible strings that e2e asserts** (grep `e2e/tests` for `getByText`/`toHaveText` first:
   e.g. "Step N of M", "1 done today", "Resume", "Pause", "Continue", "Save N tasks", "Tasks added: N",
   "About N min", "Steps from a template: "). Other copy may be polished in brand voice; strings live in
   `core/designsystem/src/commonMain/composeResources/values/strings_*.xml`.
3. **Reduced motion**: every animation goes through `HopcrumbTheme.reducedMotion` / `motionSpec` / `motionTween` / the
   brand helpers (they already snap). Mascot shows its still frame. No endless motion beside text the user must read
   (loops: idle 3×; thinking/loader/peck only while work runs; sleepy/focus may loop).
4. **Contrast** (Color.kt header): never text in brand Coral on light surfaces (use `colorScheme.primary` = CoralText for
   text accents), never white text on Coral. Coral buttons carry Ink text.
5. **Focus screen (F1) stays calm**: no confetti during a step, no looping mascot by default (README: the `focus` state is
   an owner decision — do not use it on F1). Step-done may use the short `CelebrateStepClip` (≤ 600 ms).
6. Material 3 + the shared design system only; no new libraries without telling the orchestrator.
   Compottie (`compottie-lite`) is already added.
7. Strings and accessibility rules of plan §7.1 still apply: mascot/confetti are decoration (no semantics), 48 dp targets,
   text scales to 200 %.
8. Don't commit `branding/`. Don't push. Commit your own files with prefix `ui(<area>): …` when green.
9. Build only what you touch. The `feature` module is shared by three agents working at the same time: when a compile
   error is in a file you do not own, ignore it, wait a minute and retry; do not edit other agents' files.
   Compile check: `./gradlew :feature:compileAndroidMain -q` (and once at the end `:feature:compileKotlinIosSimulatorArm64`).
   Do not run devices, emulators or e2e: the orchestrator does device runs and screenshots after you finish.

## Foundation already in `:core:designsystem` (commit 92caf6e)
- `theme/Color.kt`: `Palette` (brand tokens), light/dark schemes, `HopcrumbTheme.extendedColors`: `card`, `cardBorder`,
  `crumb`/`onCrumb`, `success`/`successContainer`, `heroWash`, `heroBrush`, `gradientTop/Bottom`, `timerRing`/
  `timerRingEnd`/`timerTrack`, `confetti`, `isDark`.
- `theme/Type.kt`: Fredoka headings (display/headline/titleLarge), Nunito body/labels; `HopcrumbTheme.timerDigits`.
- `theme/Dimens.kt`: `Spacing`, `Sizes`, shapes (8/12/16/24/28), `PillShape`.
- `theme/Motion.kt`: durations, easings (`Hop` overshoot, emphasized), `Motion.bouncy()/gentle()/snappy()`,
  `motionSpec(...)`, `motionTween(...)`.
- `brand/Mascot.kt`: `Mascot(state, …)`, `MascotSwitcher`, `MascotState`, `CelebrateStepClip`, `MascotForever`.
- `brand/HopcrumbMark.kt`: the logo bird + crumbs drawn on Canvas, `animateIn = true` pops it in.
- `brand/Effects.kt`: `Modifier.pressScale(interactionSource)`, `Modifier.enterStagger(index)`, `ConfettiBurst(trigger)`,
  `CrumbTrail(filled, total)`, `BrandBackdrop { … }` (gradient + slowly drifting crumbs).
- `component/Buttons.kt`: pill Coral `PrimaryButton` with Ink text and press-scale; pill outlined `SecondaryButton`.
