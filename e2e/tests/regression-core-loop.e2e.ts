import { describe, test } from '@e2e-dev/mobile';
import type { Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, dump, finishOnboarding, freshStart } from './support/app';

// Compact guard for the whole NONE-tier value path, reusing the helpers the focused suites use:
// onboarding (if needed) → brain dump → split → review → task detail → focus timer start/pause/done → done moment → Home.
const DUMP = 'buy milk; call the dentist; pay rent; water the plants';

/** True when the tag is already on screen (used for "onboarding if needed"). */
async function isOnScreen(screen: Screen, tag: string): Promise<boolean> {
  try {
    await expect(screen.getByTestId(tag)).toBeVisible({ timeout: 5_000 });
    return true;
  } catch {
    return false;
  }
}

describe('core loop regression', { tags: ['regression'] }, () => {
  test('onboarding → dump → split → review → task → focus (pause/resume/done) → done moment', async ({ app, device, screen }) => {
    // Fresh app. A first launch shows Welcome; a persisted onboarding state would go straight to H1.
    await freshStart({ app, device });
    if (await isOnScreen(screen, 'welcome_screen')) {
      await finishOnboarding(screen);
    }
    await expect(screen.getByTestId('dump_screen')).toBeVisible({ timeout: STEP_TIMEOUT });

    // D1 → D2: a multi-task dump takes the split/review path (semicolons are split points).
    await dump(screen, DUMP);
    await expect(screen.getByTestId('review_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('review_task_row_3')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('review_save_button').tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: STEP_TIMEOUT });

    // H1 → T1: open the first saved task. The row itself is always visible; the per-row "Break down" button can be
    // below the fold in the new Home layout, so drive the same flow through Task detail instead.
    await expect(screen.getByTestId('home_section_to_break_down')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('home_task_row_0').tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('task_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    const useTemplate = screen.getByTestId('task_use_template_button');
    if (await useTemplate.isVisible().catch(() => false)) {
      await useTemplate.tap({ timeout: STEP_TIMEOUT });
    } else {
      const breakDown = screen.getByTestId('task_break_down_button');
      if (await breakDown.isVisible().catch(() => false)) {
        await breakDown.tap({ timeout: STEP_TIMEOUT });
      }
    }
    await expect(screen.getByTestId('task_step_row_0')).toBeVisible({ timeout: STEP_TIMEOUT });

    // T1 → F1: start the timer.
    await screen.getByTestId('task_start_button').tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('focus_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    const timer = screen.getByRole('button', /minutes? left|left of \d+|Time's up/);
    await expect(timer).toBeVisible({ timeout: STEP_TIMEOUT });

    // Pause → assert paused state → resume, as in focus-controls.e2e.ts.
    await screen.getByTestId('focus_pause_button').tap({ timeout: STEP_TIMEOUT });
    await expect(timer).toHaveAccessibleName(/^Timer paused\./, { timeout: STEP_TIMEOUT });
    await screen.getByTestId('focus_pause_button').tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByText('Pause')).toBeVisible({ timeout: STEP_TIMEOUT });

    // Done on every step → C1 done moment.
    const progressText = screen.getByText(/^Step \d+ of \d+$/);
    const progress = (await progressText.textContent()) ?? '';
    const total = Number(/of (\d+)/.exec(progress)?.[1]);
    expect(total).toBeGreaterThan(0);
    for (let step = 1; step <= total; step++) {
      await expect(progressText).toHaveText(`Step ${step} of ${total}`, { timeout: STEP_TIMEOUT });
      await expect(screen.getByTestId('focus_ack')).toBeHidden({ timeout: STEP_TIMEOUT });
      await screen.getByTestId('focus_done_button').tap({ timeout: STEP_TIMEOUT });
    }

    await expect(screen.getByTestId('done_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('done_task_title')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('done_home_button').tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
  });
});
