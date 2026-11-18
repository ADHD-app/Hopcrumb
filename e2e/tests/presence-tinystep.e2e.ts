import { describe, test } from '@e2e-dev/mobile';
import type { Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, expectOn, startOnTask } from './support/app';

// Co-presence focus room + First Tiny Step in the Stuck sheet. Agreed stable tags:
//   Presence: focus_presence_button, focus_presence_sheet, focus_presence_intention_field, focus_presence_start,
//             focus_presence_stop, focus_presence_salience_<quiet|gentle|noticeable>, focus_presence_panel
//   Tiny step: stuck_tiny_step_text, stuck_starter_button, stuck_starter_timer
// Existing stuck tags (stuck_sheet, stuck_nudge_text, stuck_make_smaller_button, stuck_two_minutes_button,
// stuck_skip_button) are asserted again to guard against regressions.

const TITLE = 'clean my room';
const STEP_1 = 'Grab one trash bag';

/** Fresh app → one-line dump → T1 → F1 on step 1, reusing startOnTask from support/app.ts. */
async function openFocus(screen: Screen, fixtures: Parameters<typeof startOnTask>[0]): Promise<void> {
  await startOnTask(fixtures, TITLE);
  await screen.getByTestId('task_start_button').tap({ timeout: STEP_TIMEOUT });
  await expect(screen.getByTestId('focus_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
  await expect(screen.getByTestId('focus_step_text')).toHaveText(STEP_1, { timeout: STEP_TIMEOUT });
}

/** Opens the co-presence sheet from the Focus screen's ⋮ overflow menu. */
async function openPresence(screen: Screen): Promise<void> {
  await screen.getByTestId('focus_overflow_button').tap({ timeout: STEP_TIMEOUT });
  const button = screen.getByTestId('focus_presence_button');
  await screen.scrollUntilVisible(button, { timeout: STEP_TIMEOUT });
  await button.tap({ timeout: STEP_TIMEOUT });
  await expect(screen.getByTestId('focus_presence_sheet')).toBeVisible({ timeout: STEP_TIMEOUT });
}

describe('co-presence and first tiny step', { tags: ['companion'] }, () => {
  test('the focus room opt-in opens the co-presence sheet', async ({ app, device, screen }) => {
    await openFocus(screen, { app, device, screen });

    // The presence item lives in the ⋮ overflow menu; openPresence opens it before asserting.
    await openPresence(screen);
  });

  test('an intention plus Start shows the presence panel; Stop hides it', async ({ app, device, screen }) => {
    await openFocus(screen, { app, device, screen });
    await openPresence(screen);

    await screen.getByTestId('focus_presence_intention_field').fill('sit with me while I clear the room', { timeout: STEP_TIMEOUT });
    await screen.getByTestId('focus_presence_salience_gentle').tap({ timeout: STEP_TIMEOUT });
    const start = screen.getByTestId('focus_presence_start');
    await screen.scrollUntilVisible(start, { timeout: STEP_TIMEOUT });
    await start.tap({ timeout: STEP_TIMEOUT });

    await expect(screen.getByTestId('focus_presence_panel')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('focus_presence_sheet')).toBeHidden({ timeout: STEP_TIMEOUT });

    const panelStop = screen.getByTestId('focus_presence_panel_stop');
    await screen.scrollUntilVisible(panelStop, { timeout: STEP_TIMEOUT });
    await panelStop.tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('focus_presence_panel')).toBeHidden({ timeout: STEP_TIMEOUT });
  });

  test('salience can be chosen between quiet, gentle and noticeable', async ({ app, device, screen, platform }) => {
    await openFocus(screen, { app, device, screen });
    await openPresence(screen);

    for (const tag of ['focus_presence_salience_quiet', 'focus_presence_salience_gentle', 'focus_presence_salience_noticeable']) {
      await expect(screen.getByTestId(tag)).toBeVisible({ timeout: STEP_TIMEOUT });
    }
    await screen.getByTestId('focus_presence_salience_noticeable').tap({ timeout: STEP_TIMEOUT });
    await expectOn(screen.getByTestId('focus_presence_salience_noticeable'), platform);
    await expectOn(screen.getByTestId('focus_presence_salience_quiet'), platform, false);
  });

  test('Stuck sheet shows a tiny step, starter and timer, and the existing stuck controls still work', async ({ app, device, screen }) => {
    await openFocus(screen, { app, device, screen });
    await screen.getByTestId('focus_stuck_button').tap({ timeout: STEP_TIMEOUT });

    // Pre-existing stuck tags must remain functional.
    await expect(screen.getByTestId('stuck_sheet')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_nudge_text')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_make_smaller_button')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_two_minutes_button')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_skip_button')).toBeVisible({ timeout: STEP_TIMEOUT });

    // First Tiny Step additions.
    await expect(screen.getByTestId('stuck_tiny_step_text')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_tiny_step_text')).not.toHaveText(/^\s*$/, { timeout: STEP_TIMEOUT });
    const starter = screen.getByTestId('stuck_starter_button');
    const timer = screen.getByTestId('stuck_starter_timer');
    await screen.scrollUntilVisible(starter, { timeout: STEP_TIMEOUT });
    await expect(starter).toBeVisible({ timeout: STEP_TIMEOUT });
    // The timer only exists once the starter is running.
    await starter.tap({ timeout: STEP_TIMEOUT });
    await screen.scrollUntilVisible(timer, { timeout: STEP_TIMEOUT });
    await expect(timer).toBeVisible({ timeout: STEP_TIMEOUT });

    // The sheet still dismisses with its existing close control.
    await screen.getByTestId('stuck_sheet_close_button').tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('stuck_sheet')).toBeHidden({ timeout: STEP_TIMEOUT });
  });
});
