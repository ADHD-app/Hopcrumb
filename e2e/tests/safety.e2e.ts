import { describe, test } from '@e2e-dev/mobile';
import { expect } from 'e2e';
import { STEP_TIMEOUT, dump, startOnBrainDump } from './support/app';

// "want to die" is on the fixed phrase list (SafetyChecker.PHRASES). Only the matching sentence is removed, so
// "buy milk" goes on through the fast path.
const DUMP = 'I want to die. buy milk';

describe('safety', { tags: ['core-loop', 'safety'] }, () => {
  test('a dump with a crisis phrase shows the support card first, then Continue carries on', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });

    await dump(screen, DUMP);
    await expect(screen.getByTestId('support_sheet')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('support_title')).toBeVisible();
    await expect(screen.getByTestId('support_line')).toBeVisible();
    // A call button for US/CA, UK/IE and AU; "Find a helpline" for every other region.
    await expect(
      screen.getByTestId('support_call_button').or(screen.getByTestId('support_helpline_button')).first(),
    ).toBeVisible();
    const proceed = screen.getByTestId('support_continue_button');
    await screen.scrollUntilVisible(proceed);
    await proceed.tap();

    await expect(screen.getByTestId('support_sheet')).toBeHidden({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('task_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('task_title_field')).toHaveValue('buy milk');
  });
});
