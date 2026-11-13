import { describe, test } from '@e2e-dev/mobile';
import type { Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, expectOn, startOnTask, stepRow } from './support/app';

// Matches the "Tidy a room" template: 7 steps, step 1 "Grab one trash bag", step 2 "Put all visible trash in the bag".
const TITLE = 'clean my room';
const STEP_1 = 'Grab one trash bag';
const STEP_2 = 'Put all visible trash in the bag';

/**
 * The timer ring clears its children's semantics and speaks one description ("Timer paused. 4 of 4 minutes left"),
 * so it is read by its accessible name; the `focus_timer` tag sits on the wrapper around it.
 */
function timer(screen: Screen) {
  return screen.getByRole('button', /minutes? left|left of \d+|Time's up/);
}

async function openFocus(screen: Screen): Promise<void> {
  await screen.getByTestId('task_start_button').tap();
  await expect(screen.getByTestId('focus_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
  await expect(screen.getByTestId('focus_step_text')).toHaveText(STEP_1, { timeout: STEP_TIMEOUT });
}

describe('focus controls', { tags: ['core-loop'] }, () => {
  test('pause, resume and +2 / +5 change the remaining time', async ({ app, device, screen }) => {
    await startOnTask({ app, device, screen }, TITLE);
    await openFocus(screen);
    await expect(timer(screen)).toBeVisible({ timeout: STEP_TIMEOUT });

    // Paused, the remaining minutes stop moving, so the +2 / +5 changes are exact.
    await screen.getByTestId('focus_pause_button').tap();
    await expect(timer(screen)).toHaveAccessibleName(/^Timer paused\. (\d+) of \d+ minutes left$/, { timeout: STEP_TIMEOUT });
    await expect(screen.getByText('Resume')).toBeVisible();
    const pausedAt = Number(/paused\. (\d+) of/.exec(await accessibleName(screen))?.[1]);

    await screen.getByTestId('focus_add_2_button').tap();
    await expect(timer(screen)).toHaveAccessibleName(new RegExp(`^Timer paused\\. ${pausedAt + 2} of \\d+ minutes left$`), { timeout: STEP_TIMEOUT });
    await screen.getByTestId('focus_add_5_button').tap();
    await expect(timer(screen)).toHaveAccessibleName(new RegExp(`^Timer paused\\. ${pausedAt + 7} of \\d+ minutes left$`), { timeout: STEP_TIMEOUT });

    await screen.getByTestId('focus_pause_button').tap();

    await expect(screen.getByText('Pause')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(timer(screen)).not.toHaveAccessibleName(/paused/);
  });

  test('Skip moves the step to the end of the list', async ({ app, device, screen, platform }) => {
    await startOnTask({ app, device, screen }, TITLE);
    await openFocus(screen);

    await screen.getByTestId('focus_overflow_button').tap();
    await screen.getByTestId('focus_skip_button').tap();
    await expect(screen.getByTestId('focus_step_text')).toHaveText(STEP_2, { timeout: STEP_TIMEOUT });
    await screen.getByTestId('focus_back_button').tap();

    await expect(screen.getByTestId('task_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(stepRow(screen, platform, 1, STEP_2)).toBeVisible({ timeout: STEP_TIMEOUT });
    const last = stepRow(screen, platform, 7, STEP_1);
    await screen.scrollUntilVisible(last);
    await expect(last).toBeVisible();
  });

  test('"I\'m stuck" opens a sheet with one small nudge', async ({ app, device, screen }) => {
    await startOnTask({ app, device, screen }, TITLE);
    await openFocus(screen);

    await screen.getByTestId('focus_stuck_button').tap();

    await expect(screen.getByTestId('stuck_sheet')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_nudge_text')).toHaveText(/\w{3,}/, { timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_nudge_text')).not.toHaveText(/Thinking of a first move/);
    await expect(screen.getByTestId('stuck_make_smaller_button')).toBeVisible();
    await expect(screen.getByTestId('stuck_two_minutes_button')).toBeVisible();
    await expect(screen.getByTestId('stuck_skip_button')).toBeVisible();
  });

  test('leaving Focus keeps the progress on Task detail', async ({ app, device, screen, platform }) => {
    await startOnTask({ app, device, screen }, TITLE);
    await openFocus(screen);
    await screen.getByTestId('focus_done_button').tap();
    await expect(screen.getByTestId('focus_step_text')).toHaveText(STEP_2, { timeout: STEP_TIMEOUT });

    await screen.getByTestId('focus_back_button').tap();

    await expect(screen.getByTestId('task_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expectOn(screen.getByTestId('task_step_row_0_check'), platform);
    await expectOn(screen.getByTestId('task_step_row_1_check'), platform, false);
    await expect(screen.getByText('Continue')).toBeVisible();
  });
});

/** The timer's current accessible name, read from the screen tree (a locator read gives text, not the name). */
async function accessibleName(screen: Screen): Promise<string> {
  const line = (await screen.tree()).split('\n').find((l) => /button "[^"]*minutes? left/.test(l)) ?? '';
  return /"([^"]*)"/.exec(line)?.[1] ?? '';
}
