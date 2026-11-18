import { describe, test } from '@e2e-dev/mobile';
import { expect } from 'e2e';
import { LAUNCH_TIMEOUT, STEP_TIMEOUT, startOnBrainDump } from './support/app';

const TEXT = 'call the bank about the new card';

describe('brain dump draft', { tags: ['core-loop'] }, () => {
  test('a dump survives the app being killed and reopens with its text', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await screen.getByTestId('dump_text_field').fill(TEXT);
    // "Draft saved" shows once the debounced save (AC-F2-3) has reached the database. Home's new cards can push
    // the indicator below the fold, so treat it as a best-effort readiness signal and wait the debounce regardless.
    try {
      await expect(screen.getByTestId('dump_draft_indicator')).toBeVisible({ timeout: 3_000 });
    } catch {
      await new Promise((resolve) => setTimeout(resolve, 1_500));
    }

    await device.closeApp();
    await app.open();

    await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: LAUNCH_TIMEOUT });
    await expect(screen.getByTestId('home_unfinished_dump_row')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('home_unfinished_dump_row').tap();
    await expect(screen.getByTestId('dump_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('dump_text_field')).toHaveValue(TEXT, { timeout: STEP_TIMEOUT });
  });
});
