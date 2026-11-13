import { test } from '@e2e-dev/mobile';
import { expect } from 'e2e';
import { LAUNCH_TIMEOUT, STEP_TIMEOUT, freshStart, skipOnboarding } from './support/app';

// Deterministic: no model, no API key.
// `home_screen` is Modifier.testTag("home_screen") on the Home screen root.
// Android sees it as a resource-id because the root sets
// Modifier.semantics { testTagsAsResourceId = true }; iOS reads it as the accessibility identifier.
test('launches on the Home screen', { tags: ['smoke'] }, async ({ app, device, screen }) => {
  // A fresh install shows Welcome first; once onboarding is done every launch opens Home.
  await freshStart({ app, device });
  await skipOnboarding(screen);

  await app.open();

  await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: LAUNCH_TIMEOUT });
  await expect(screen.getByTestId('home_dump_button')).toBeVisible({ timeout: STEP_TIMEOUT });
});
