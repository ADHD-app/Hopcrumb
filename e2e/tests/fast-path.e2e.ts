import { describe, test } from '@e2e-dev/mobile';
import { expect } from 'e2e';
import { STEP_TIMEOUT, dump, startOnBrainDump } from './support/app';

describe('fast path', { tags: ['core-loop'] }, () => {
  test('a one-line dump goes from template to Done and counts as done today', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });

    // D1 → T1 (fast path: one line, no split). On the NONE tier the breakdown that starts automatically is the
    // keyword template match (AC-F3-1, AC-F4-1, AC-F4-6): its steps are applied and labelled.
    await dump(screen, 'clean the kitchen');
    await expect(screen.getByTestId('task_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('task_step_row_0')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByText(/^Steps from a template: /)).toBeVisible();

    // T1 → F1 on step 1.
    await screen.getByTestId('task_start_button').tap();
    await expect(screen.getByTestId('focus_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    // focus_progress is a group; its "Step i of n" text is its own node.
    const progressText = screen.getByText(/^Step \d+ of \d+$/);
    await expect(progressText).toHaveText(/^Step 1 of \d+$/, { timeout: STEP_TIMEOUT });
    const progress = (await progressText.textContent()) ?? '';
    const total = Number(/of (\d+)/.exec(progress)?.[1]);
    expect(total).toBeGreaterThan(1);

    // Done on every step; each tap waits for the next step to be on screen first.
    for (let step = 1; step <= total; step++) {
      await expect(progressText).toHaveText(`Step ${step} of ${total}`, { timeout: STEP_TIMEOUT });
      // The step underneath changes while the "Step done" check (focus_ack) still shows; Done is ignored until it goes.
      await expect(screen.getByTestId('focus_ack')).toBeHidden({ timeout: STEP_TIMEOUT });
      await screen.getByTestId('focus_done_button').tap();
    }

    // C1 → H1.
    await expect(screen.getByTestId('done_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('done_task_title')).toContainText('clean the kitchen', { ignoreCase: true });
    await screen.getByTestId('done_home_button').tap();

    await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_done_header')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByText('1 done today')).toBeVisible();
  });

  test('"Save as one task" suggests a template and "Use this template" applies it', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await screen.getByTestId('dump_text_field').fill('clean the kitchen');
    await screen.getByTestId('dump_save_one_button').tap();
    await expect(screen.getByTestId('task_template_suggestion')).toBeVisible({ timeout: STEP_TIMEOUT });

    await screen.getByTestId('task_use_template_button').tap();

    await expect(screen.getByTestId('task_step_row_0')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByText(/^Steps from a template: /)).toBeVisible();
    await expect(screen.getByTestId('task_template_suggestion')).toBeHidden();
    await expect(screen.getByTestId('task_start_button')).toBeVisible();
  });
});
