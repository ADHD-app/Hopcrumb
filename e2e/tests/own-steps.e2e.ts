import { describe, test } from '@e2e-dev/mobile';
import type { Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, expectOn, scrollUp, startOnTask } from './support/app';

// No template keyword in it (BuiltInTemplates.kt), so the NONE tier applies the Generic starter.
const TITLE = 'fix the bike chain';

/** Types step `index` into its edit field and closes the edit with the check button. */
async function writeStep(screen: Screen, index: number, text: string): Promise<void> {
  const field = screen.getByTestId(`task_step_edit_field_${index}`);
  await field.fill(text);
  await expect(field).toHaveValue(text);
  await screen.getByTestId(`task_step_edit_done_${index}`).tap();
  await expect(screen.getByTestId(`task_step_row_${index}`)).toBeVisible({ timeout: STEP_TIMEOUT });
}

/** Opens the time chip of step `index` and picks `minutes`. */
async function setEstimate(screen: Screen, index: number, minutes: number): Promise<void> {
  await screen.getByTestId(`task_step_row_${index}_time`).tap();
  await screen.getByTestId(`estimate_option_${minutes}`).tap();
  await expect(screen.getByTestId('estimate_picker_sheet')).toBeHidden({ timeout: STEP_TIMEOUT });
}

describe('write my own steps', { tags: ['core-loop'] }, () => {
  test('own steps can be added, deleted with undo and checked off, and the total follows', async ({ app, device, screen, platform }) => {
    await startOnTask({ app, device, screen }, TITLE);
    await expect(screen.getByTestId('task_step_row_0')).toBeVisible({ timeout: STEP_TIMEOUT });

    // "Write my own steps" clears the starter list and opens an empty step 1 (AC-F4-7).
    // Below the Start bar on a smaller phone (iPhone 11); CMP on iOS reports it "visible" there, so drag the list up.
    const writeOwn = screen.getByTestId('task_write_own_button');
    await scrollUp(screen, 'task_screen', writeOwn);
    await screen.scrollUntilVisible(writeOwn);
    await writeOwn.tap();
    await expect(screen.getByTestId('task_step_edit_field_0')).toBeVisible({ timeout: STEP_TIMEOUT });
    // Its undo bar ("New steps are in.", 6 s) lies over the lower rows; on a phone with the keyboard up it covers the
    // row being written, so let it go before typing.
    await expect(screen.getByTestId('task_snackbar')).toBeHidden({ timeout: STEP_TIMEOUT });
    await writeStep(screen, 0, 'Find the chain tool');
    for (const [index, text] of [[1, 'Take the old chain off'], [2, 'Fit the new chain']] as const) {
      await screen.getByTestId('task_add_step_button').tap();
      await expect(screen.getByTestId(`task_step_edit_field_${index}`)).toBeVisible({ timeout: STEP_TIMEOUT });
      await writeStep(screen, index, text);
    }
    await expect(screen.getByTestId('task_step_row_3')).toBeHidden();
    // No estimates yet: no total (not "About 0 min+").
    await expect(screen.getByTestId('task_total_time')).toBeHidden();

    // Estimates make the header total: 5 + 10 + 15.
    await setEstimate(screen, 0, 5);
    await setEstimate(screen, 1, 10);
    await setEstimate(screen, 2, 15);
    await expect(screen.getByTestId('task_total_time')).toHaveText('About 30 min', { timeout: STEP_TIMEOUT });

    // Delete step 3 → total drops; Undo brings it back.
    await screen.getByTestId('task_step_menu_2').tap();
    await screen.getByTestId('task_step_menu_2_delete').tap();
    await expect(screen.getByTestId('task_step_row_2')).toBeHidden({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('task_total_time')).toHaveText('About 15 min', { timeout: STEP_TIMEOUT });
    await screen.getByTestId('task_snackbar_action').tap();
    await expect(screen.getByText('Fit the new chain')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('task_total_time')).toHaveText('About 30 min', { timeout: STEP_TIMEOUT });

    // Check off step 1: it no longer counts, and the primary action becomes Continue.
    await expect(screen.getByTestId('task_snackbar')).toBeHidden({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('task_step_row_0_check').tap();

    await expectOn(screen.getByTestId('task_step_row_0_check'), platform);
    await expect(screen.getByTestId('task_total_time')).toHaveText('About 25 min', { timeout: STEP_TIMEOUT });
    await expect(screen.getByText('Continue')).toBeVisible();
  });
});
