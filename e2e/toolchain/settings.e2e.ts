import { test } from '@e2e-dev/mobile';
import { expect } from 'e2e';

test('Android Settings opens', { platforms: ['android'] }, async ({ app, screen }) => {
  await app.open();
  await expect(screen.getByText(/^Network (&|and) internet$/).first()).toBeVisible({ timeout: 30_000 });
});

test('iOS Settings opens', { platforms: ['ios'] }, async ({ app, screen }) => {
  await app.open();
  await expect(screen.getByRole('button', 'General')).toBeVisible({ timeout: 30_000 });
});
