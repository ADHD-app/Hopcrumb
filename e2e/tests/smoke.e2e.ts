import { test } from '@e2e-dev/mobile';
import { expect } from 'e2e';

// Deterministic: no model, no API key.
// `home_screen` is Modifier.testTag("home_screen") on the Home screen root.
// Android sees it as a resource-id because the root sets
// Modifier.semantics { testTagsAsResourceId = true }; iOS reads it as the accessibility identifier.
test('launches on the Home screen', { tags: ['smoke'] }, async ({ app, screen }) => {
  await app.open();
  await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: 30_000 });
});
