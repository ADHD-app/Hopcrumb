import { describe, test } from '@e2e-dev/mobile';
import type { Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, dump, expectOn, scrollUp, startOnBrainDump } from './support/app';

/** From D1 (fresh app) back to H1 and into S1. */
async function openSettings(screen: Screen): Promise<void> {
  await screen.getByTestId('dump_back_button').tap();
  await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
  await screen.getByTestId('home_settings_button').tap();
  await expect(screen.getByTestId('settings_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
}

describe('settings', { tags: ['settings'] }, () => {
  test('the dark theme can be chosen', async ({ app, device, screen, platform }) => {
    await startOnBrainDump({ app, device, screen });
    await openSettings(screen);
    await screen.getByTestId('settings_row_appearance').tap();
    await expect(screen.getByTestId('settings_appearance_screen')).toBeVisible({ timeout: STEP_TIMEOUT });

    await screen.getByTestId('settings_theme_dark').tap();

    await expectOn(screen.getByTestId('settings_theme_dark'), platform);
    await expectOn(screen.getByTestId('settings_theme_system'), platform, false);
    await app.screenshot('dark-theme');
  });

  test('Your data shows the numbers counted on the phone', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await dump(screen, 'clean the kitchen');
    await expect(screen.getByTestId('task_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('task_back_button').tap();
    await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('home_settings_button').tap();

    await screen.getByTestId('settings_row_data').tap();

    await expect(screen.getByTestId('settings_data_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    const tasksAdded = screen.getByText('Tasks added: 1');
    await screen.scrollUntilVisible(tasksAdded);
    await expect(tasksAdded).toBeVisible();
    await expect(screen.getByText('Tasks done: 0')).toBeVisible();
  });

  test('Delete all data asks twice and returns to Welcome', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await openSettings(screen);
    await screen.getByTestId('settings_row_data').tap();
    await expect(screen.getByTestId('settings_data_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    const deleteAll = screen.getByTestId('settings_delete_all_button');
    // Below the fold on a smaller screen (see scrollUp); once S1 has left the tree, drag the page up.
    await expect(screen.getByTestId('settings_screen')).toBeHidden({ timeout: STEP_TIMEOUT });
    await scrollUp(screen, 'settings_data_screen', deleteAll);
    await deleteAll.tap();

    await screen.getByTestId('settings_delete_confirm_1_button').tap();
    await screen.getByTestId('settings_delete_confirm_2_button').tap();

    await expect(screen.getByTestId('welcome_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('welcome_skip_button')).toBeVisible();
  });
});
