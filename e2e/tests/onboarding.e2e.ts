import { describe, test } from '@e2e-dev/mobile';
import { expect } from 'e2e';
import { LAUNCH_TIMEOUT, STEP_TIMEOUT, finishOnboarding, freshStart } from './support/app';

describe('onboarding', { tags: ['onboarding'] }, () => {
  test('first launch walks Welcome and How it works into the brain dump', async ({ app, device, screen }) => {
    await freshStart({ app, device });

    await expect(screen.getByTestId('welcome_screen')).toBeVisible({ timeout: LAUNCH_TIMEOUT });
    await expect(screen.getByTestId('welcome_headline')).toBeVisible();
    await finishOnboarding(screen);

    await expect(screen.getByTestId('dump_text_field')).toBeVisible();
    await expect(screen.getByTestId('welcome_screen')).toBeHidden();
  });

  test('a relaunch after onboarding skips straight to Home', async ({ app, device, screen }) => {
    await freshStart({ app, device });
    await finishOnboarding(screen);

    await app.open();

    await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: LAUNCH_TIMEOUT });
    await expect(screen.getByTestId('welcome_screen')).toBeHidden({ timeout: STEP_TIMEOUT });
  });
});
