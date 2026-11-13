import { expect } from 'e2e';
import type { App, Screen } from 'e2e';
import type { Device } from '@e2e-dev/mobile';

/**
 * Shared steps for the Hopcrumb core-loop suite. Every test starts from a clean app (no data, onboarding not done)
 * and drives the UI only through test tags (docs/test-tags.md), so the suite runs without a model.
 */

/** Long enough for a cold start of a debug build on an emulator. */
export const LAUNCH_TIMEOUT = 30_000;
/** Screen transitions, DB writes and the template match. */
export const STEP_TIMEOUT = 10_000;

interface FreshStartFixtures {
  app: App;
  device: Device;
}

/**
 * Launches the app with no data. On an emulator or simulator `app.clearState()` wipes the app's data
 * (`pm clear` on Android, the app container on iOS) and relaunches it. A physical iPhone cannot clear one app's
 * data, so with `E2E_REAL_DEVICE=1` the build is reinstalled (needs `E2E_IOS_APP` / `E2E_ANDROID_APK`).
 */
export async function freshStart({ app, device }: FreshStartFixtures): Promise<void> {
  if (process.env.E2E_REAL_DEVICE) {
    await device.installApp(undefined, { reinstall: true });
    await app.open();
  } else {
    await app.clearState();
  }
}

/** O1 → O2 → D1. O2 shows one of several button sets depending on which AI tier the device offers. */
export async function finishOnboarding(screen: Screen): Promise<void> {
  await screen.getByTestId('welcome_start_button').tap({ timeout: LAUNCH_TIMEOUT });
  await expect(screen.getByTestId('how_it_works_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
  const next = screen
    .getByTestId('how_it_works_continue_button')
    .or(screen.getByTestId('how_it_works_not_now_button'))
    .or(screen.getByTestId('how_it_works_templates_button'));
  // Continue is disabled for up to 2 s while the tier is detected; tap waits until it is enabled.
  await next.first().tap({ timeout: STEP_TIMEOUT });
  await expect(screen.getByTestId('dump_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
}

/** O1 "Skip" lands on D1 with H1 underneath. */
export async function skipOnboarding(screen: Screen): Promise<void> {
  await screen.getByTestId('welcome_skip_button').tap({ timeout: LAUNCH_TIMEOUT });
  await expect(screen.getByTestId('dump_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
}

/** Fresh app, onboarding skipped, on D1 ready to type. */
export async function startOnBrainDump(fixtures: FreshStartFixtures & { screen: Screen }): Promise<void> {
  await freshStart(fixtures);
  await skipOnboarding(fixtures.screen);
}

/** Types a dump on D1 and taps "Sort it out". */
export async function dump(screen: Screen, text: string): Promise<void> {
  await screen.getByTestId('dump_text_field').fill(text);
  await screen.getByTestId('dump_continue_button').tap();
}

/** Fresh app → one-line dump → T1 for that task. */
export async function startOnTask(fixtures: FreshStartFixtures & { screen: Screen }, title: string): Promise<void> {
  await startOnBrainDump(fixtures);
  await dump(fixtures.screen, title);
  await expect(fixtures.screen.getByTestId('task_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
}

type Locator = ReturnType<Screen['getByTestId']>;

/**
 * Checkbox and radio state: Compose reports it as `checked` on Android and as the `selected` trait on iOS.
 */
export async function expectOn(locator: Locator, platform: string, on = true): Promise<void> {
  const matcher = expect(locator);
  if (platform === 'ios') {
    await (on ? matcher.toBeSelected({ timeout: STEP_TIMEOUT }) : matcher.not.toBeSelected());
  } else {
    await (on ? matcher.toBeChecked({ timeout: STEP_TIMEOUT }) : matcher.not.toBeChecked());
  }
}

/**
 * A T1 step row by its spoken label "Step n. <text>". Android exposes it as a group inside the tagged row; iOS folds
 * the row into one button whose label starts with it.
 */
export function stepRow(screen: Screen, platform: string, number: number, text: string): Locator {
  const label = `Step ${number}. ${text}`;
  return platform === 'ios'
    ? screen.getByRole('button', new RegExp(`^${label.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}(,|$)`))
    : screen.getByRole('group', label);
}

/**
 * Scrolls a screen's content up by about half a screen with a slow drag. A quick directional swipe is not taken as a
 * scroll by Compose on iOS, and CMP reports off-screen nodes inside the viewport there, so `scrollUntilVisible` alone
 * may not move. Coordinates come from the screen root, so it works at any resolution.
 */
export async function scrollUp(screen: Screen, screenTag: string, settleOn: Locator): Promise<void> {
  const box = await screen.getByTestId(screenTag).boundingBox();
  if (!box) throw new Error(`${screenTag} has no bounds`);
  const x = box.x + box.width / 2;
  await screen.swipe({
    from: { x, y: box.y + box.height * 0.8 },
    to: { x, y: box.y + box.height * 0.3 },
    duration: 600,
  });
  // A tap while the list still glides only stops the glide: wait until `settleOn` stays put between two reads.
  let last = Number.NaN;
  await expect
    .poll(
      async () => {
        const y = (await settleOn.boundingBox())?.y ?? Number.NaN;
        const still = y === last;
        last = y;
        return still;
      },
      { timeout: STEP_TIMEOUT, interval: 250 },
    )
    .toBe(true);
}

/**
 * Scrolls T1 down to the source label under the step list (AC-F4-9) and returns it. The branded header card pushes the
 * label below the fold on phones; the Start bar stays fixed, so it is a safe place to settle on.
 */
export async function revealSourceLabel(screen: Screen): Promise<Locator> {
  const label = screen.getByText(/^Steps from a template: /);
  await scrollUp(screen, 'task_screen', screen.getByTestId('task_start_button'));
  await screen.scrollUntilVisible(label);
  return label;
}
