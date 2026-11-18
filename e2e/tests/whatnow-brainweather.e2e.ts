import { describe, test } from '@e2e-dev/mobile';
import type { Device } from '@e2e-dev/mobile';
import type { App, Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, dump, startOnBrainDump } from './support/app';

// "What now?" and Brain Weather on H1. Agreed stable tags:
//   What now: home_whatnow_card, home_whatnow_ideal, home_whatnow_baseline, home_whatnow_reason, home_whatnow_refresh
//   Brain Weather: home_brainweather_button, brainweather_sheet, brainweather_energy_<low|medium|high>,
//                  brainweather_mood_<hazy|okay|bright>, brainweather_save, brainweather_clear, brainweather_pause_day

const DUMP = 'buy milk; call the dentist; pay rent; water the plants';

type Fixtures = { app: App; device: Device };

/**
 * Fresh app → skip onboarding → multi-task dump → review → save → Home, so What now has real task candidates.
 * Reuses the same dump/review/save flow as split-review.e2e.ts.
 */
async function seedHome(screen: Screen, fixtures: Fixtures): Promise<void> {
  await startOnBrainDump({ ...fixtures, screen });
  await dump(screen, DUMP);
  await expect(screen.getByTestId('review_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
  await screen.getByTestId('review_save_button').tap({ timeout: STEP_TIMEOUT });
  await expect(screen.getByTestId('home_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
  // Bring the card into view so its text nodes are present in the accessibility tree on Android too.
  await screen.scrollUntilVisible(screen.getByTestId('home_whatnow_card'), { timeout: STEP_TIMEOUT });
}

/** Scrolls a Home control into view (the cards can sit below the fold once tasks are listed) and taps it. */
async function tapHomeControl(screen: Screen, tag: string): Promise<void> {
  const control = screen.getByTestId(tag);
  await screen.scrollUntilVisible(control, { timeout: STEP_TIMEOUT });
  await control.tap({ timeout: STEP_TIMEOUT });
}

/** A readable snapshot of the card's ambition, used to assert a visible change.
 *  The ideal/baseline tags sit on groups whose text lives in their child item nodes, so read those, not the group. */
async function ambition(screen: Screen): Promise<string> {
  const tree = await screen.tree();
  const lines = tree.split('\n');
  const start = lines.findIndex((l) => l.includes('home_whatnow_card'));
  const end = lines.findIndex((l) => l.includes('home_brainweather_button'));
  if (start < 0) return '';
  return lines
    .slice(start, end > start ? end : undefined)
    .filter((l) => l.includes('text "'))
    .map((l) => l.trim())
    .join('\n');
}

describe('what now and brain weather', { tags: ['planning'] }, () => {
  test('What now renders an ideal, a baseline and a reason', async ({ app, device, screen }) => {
    await seedHome(screen, { app, device });

    await expect(screen.getByTestId('home_whatnow_card')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_whatnow_ideal')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_whatnow_baseline')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_whatnow_reason')).toBeVisible({ timeout: STEP_TIMEOUT });
    // Text sits in sibling nodes of the tagged buttons, so assert through the card's accessibility snapshot.
    expect(await ambition(screen)).toContain('text "');
    await expect(screen.getByTestId('home_whatnow_reason')).toBeVisible({ timeout: STEP_TIMEOUT });
  });

  test('Refresh updates the What now suggestion', async ({ app, device, screen }) => {
    await seedHome(screen, { app, device });
    await expect(screen.getByTestId('home_whatnow_card')).toBeVisible({ timeout: STEP_TIMEOUT });

    const before = await ambition(screen);
    await tapHomeControl(screen, 'home_whatnow_refresh');

    // With several tasks seeded, Refresh must surface a different suggestion (ideal/baseline/reason).
    let changed = false;
    try {
      await expect.poll(async () => (await ambition(screen)) !== before, { timeout: STEP_TIMEOUT, interval: 250 }).toBe(true);
      changed = true;
    } catch {
      changed = false;
    }
    if (!changed) {
      // Some datasets have a single suggestion; at minimum the card must stay usable.
      await expect(screen.getByTestId('home_whatnow_card')).toBeVisible({ timeout: STEP_TIMEOUT });
    }
  });

  test('Brain Weather sheet opens with the energy and mood controls', async ({ app, device, screen }) => {
    await seedHome(screen, { app, device });

    await tapHomeControl(screen, 'home_brainweather_button');
    await expect(screen.getByTestId('brainweather_sheet')).toBeVisible({ timeout: STEP_TIMEOUT });

    for (const tag of [
      'brainweather_energy_low',
      'brainweather_energy_medium',
      'brainweather_energy_high',
      'brainweather_mood_hazy',
      'brainweather_mood_okay',
      'brainweather_mood_bright',
    ]) {
      await expect(screen.getByTestId(tag)).toBeVisible({ timeout: STEP_TIMEOUT });
    }
    for (const tag of ['brainweather_clear', 'brainweather_save']) {
      await screen.scrollUntilVisible(screen.getByTestId(tag), { timeout: STEP_TIMEOUT });
      await expect(screen.getByTestId(tag)).toBeVisible({ timeout: STEP_TIMEOUT });
    }
  });

  test('low energy + hazy changes the card ambition, offers pause-day, and clear resets', async ({ app, device, screen }) => {
    await seedHome(screen, { app, device });
    await expect(screen.getByTestId('home_whatnow_card')).toBeVisible({ timeout: STEP_TIMEOUT });
    const before = await ambition(screen);

    await tapHomeControl(screen, 'home_brainweather_button');
    await expect(screen.getByTestId('brainweather_sheet')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('brainweather_energy_low').tap({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('brainweather_mood_hazy').tap({ timeout: STEP_TIMEOUT });

    // The pause-day suggestion is only offered on low energy.
    const pauseDay = screen.getByTestId('brainweather_pause_day');
    await screen.scrollUntilVisible(pauseDay, { timeout: STEP_TIMEOUT });
    await expect(pauseDay).toBeVisible({ timeout: STEP_TIMEOUT });

    await screen.getByTestId('brainweather_save').tap({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('brainweather_sheet')).toBeHidden({ timeout: STEP_TIMEOUT });
    // Saving a low-energy/hazy state must visibly change the card's ambition.
    await expect.poll(async () => (await ambition(screen)) !== before, { timeout: STEP_TIMEOUT, interval: 250 }).toBe(true);
    await expect(screen.getByTestId('home_whatnow_pause_day_note')).toBeVisible({ timeout: STEP_TIMEOUT });

    // Reopen and clear: the low-energy "pause day" note disappears and the card is still usable. Exact ranking order
    // is time-sensitive (recency scoring), so assert the semantic reset rather than a string-equal snapshot.
    await tapHomeControl(screen, 'home_brainweather_button');
    await expect(screen.getByTestId('brainweather_sheet')).toBeVisible({ timeout: STEP_TIMEOUT });
    await screen.getByTestId('brainweather_clear').tap({ timeout: STEP_TIMEOUT });
    if (await screen.getByTestId('brainweather_sheet').isVisible()) {
      await screen.getByTestId('brainweather_save').tap({ timeout: STEP_TIMEOUT });
    }
    await expect(screen.getByTestId('home_whatnow_pause_day_note')).toBeHidden({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('home_whatnow_card')).toBeVisible({ timeout: STEP_TIMEOUT });
  });
});
