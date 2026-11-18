import { describe, test } from '@e2e-dev/mobile';
import { expect } from 'e2e';
import { STEP_TIMEOUT, dump, scrollUp, startOnBrainDump } from './support/app';

// ";" keeps the dump off the fast path and is a split point of the rule splitter (AC-F3-1, AC-F3-4).
const DUMP = 'buy milk; call the dentist; pay rent; water the plants';

describe('split and review', { tags: ['core-loop'] }, () => {
  test('a multi-task dump is reviewed, edited and saved to Home', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });

    await dump(screen, DUMP);
    await expect(screen.getByTestId('review_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('review_task_row_3')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('review_task_row_4')).toBeHidden();
    await expect(screen.getByTestId('review_task_row_0')).toHaveValue('buy milk');
    await expect(screen.getByText('Save 4 tasks')).toBeVisible();

    // Edit one title.
    await screen.getByTestId('review_task_row_0').fill('buy oat milk');
    await expect(screen.getByTestId('review_task_row_0')).toHaveValue('buy oat milk');

    // Delete one, undo: the row comes back. On a small phone the keyboard and the card rows push row 3 below the fold
    // (iOS still lists it, at a point on the Save bar), so close the keyboard with the title's Done key and drag the
    // list up first.
    await screen.getByTestId('review_task_row_0').press('Enter');
    await expect(screen.getByTestId('review_task_row_0')).toHaveValue('buy oat milk');
    await scrollUp(screen, 'review_screen', screen.getByTestId('review_save_button'));
    await screen.scrollUntilVisible(screen.getByTestId('review_task_menu_3'));
    await screen.getByTestId('review_task_menu_3').tap();
    await screen.getByTestId('review_task_delete_3').tap();
    await expect(screen.getByTestId('review_task_row_3')).toBeHidden({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('review_snackbar_action').tap();
    await expect(screen.getByTestId('review_task_row_3')).toHaveValue('water the plants', { timeout: STEP_TIMEOUT });

    // Delete another one for good, then save.
    await screen.getByTestId('review_task_menu_2').tap();
    await screen.getByTestId('review_task_delete_2').tap();
    await expect(screen.getByTestId('review_task_row_3')).toBeHidden({ timeout: STEP_TIMEOUT });
    await expect(screen.getByText('Save 3 tasks')).toBeVisible();
    await screen.getByTestId('review_save_button').tap();

    // H1: three new tasks without steps sit under "To break down".
    await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    // The new "What now?" and Brain Weather cards sit above the task list; scroll the rows into view.
    await scrollUp(screen, 'home_screen', screen.getByTestId('home_section_to_break_down'));
    await expect(screen.getByTestId('home_section_to_break_down')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_section_ready')).toBeHidden();
    await expect(screen.getByTestId('home_task_row_2')).toBeVisible();
    await expect(screen.getByTestId('home_task_row_3')).toBeHidden();
    // Task titles can also appear in the "What now?" suggestions; `.first()` keeps the assertion on the task list.
    await expect(screen.getByText('buy oat milk').first()).toBeVisible();
    await expect(screen.getByText('call the dentist').first()).toBeVisible();
    await expect(screen.getByText('water the plants').first()).toBeVisible();
    await expect(screen.getByText('pay rent').first()).toBeHidden();
  });
});
