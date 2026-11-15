import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { describe, test } from '@e2e-dev/mobile';
import type { Device } from '@e2e-dev/mobile';
import type { Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, startOnTask } from './support/app';

/**
 * Focus timer on the lock screen (docs/plans/FOCUS_LOCK_SCREEN.md §9, e2e). Android only: the iOS Live Activity
 * lives on the lock screen, which agent-device cannot reach, so iOS is a manual checklist in docs/spikes/RESULTS.md.
 *
 * The step's timer is read from the Focus ring's spoken name "N of M minutes left": +5 min moves both N and the
 * planned total M by 5, and M does not tick, so the check on M is exact.
 */
const TITLE = 'clean my room';
const STEP_1 = 'Grab one trash bag';

const run = promisify(execFile);

/** Opens the notification shade with adb's status-bar command (touches no setting, closes on the next Home). */
async function openShade(device: Device): Promise<void> {
  await run('adb', ['-s', device.unstable_raw.deviceId, 'shell', 'cmd', 'statusbar', 'expand-notifications']);
}

async function closeShade(device: Device): Promise<void> {
  await run('adb', ['-s', device.unstable_raw.deviceId, 'shell', 'cmd', 'statusbar', 'collapse']);
}

/**
 * Taps a node of the system shade. The engine refuses taps that leave the app under test (the shade belongs to
 * System UI), so the tap goes through adb at the centre of the node's bounds.
 */
async function tapInShade(device: Device, screen: Screen, text: string): Promise<void> {
  const box = await screen.getByText(text).boundingBox();
  if (!box) throw new Error(`"${text}" has no bounds in the shade`);
  const x = Math.round(box.x + box.width / 2);
  const y = Math.round(box.y + box.height / 2);
  await run('adb', ['-s', device.unstable_raw.deviceId, 'shell', 'input', 'tap', String(x), String(y)]);
}

function timer(screen: Screen) {
  return screen.getByRole('button', /minutes? left|left of \d+|Time's up/);
}

/** The planned total M from "N of M minutes left" (or "Less than a minute left of M"). */
async function plannedMinutes(screen: Screen): Promise<number> {
  const line = (await screen.tree()).split('\n').find((l) => /button "[^"]*(minutes? left|left of \d+)/.test(l)) ?? '';
  const name = /"([^"]*)"/.exec(line)?.[1] ?? '';
  return Number(/of (\d+)/.exec(name)?.[1] ?? Number.NaN);
}

describe('focus on the lock screen', { tags: ['core-loop'], platforms: ['android'] }, () => {
  test('+5 min in the notification shade moves the Focus timer by five minutes', async ({ app, device, screen }) => {
    await closeShade(device); // a shade left open by an earlier run would cover the app
    await startOnTask({ app, device, screen }, TITLE);
    // After startOnTask: its `pm clear` resets runtime permissions.
    await device.setPermission('notifications', 'grant');
    await device.dismissKeyboard(); // the fast path leaves the title field focused; the keyboard would eat the tap
    await screen.getByTestId('task_start_button').tap();
    await expect(screen.getByTestId('focus_step_text')).toHaveText(STEP_1, { timeout: STEP_TIMEOUT });
    await expect(timer(screen)).toBeVisible({ timeout: STEP_TIMEOUT });
    const before = await plannedMinutes(screen);
    expect(before).toBeGreaterThan(0);

    await device.home();
    await openShade(device);
    await expect(screen.getByText(STEP_1)).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByText('+5 min')).toBeVisible({ timeout: STEP_TIMEOUT });
    await tapInShade(device, screen, '+5 min');
    await closeShade(device);
    await device.home();
    await app.open();
    // Reopening may land on Home (a cold start) or straight back on Focus.
    const resume = screen.getByTestId('home_continue_button');
    await expect(resume.or(screen.getByTestId('focus_step_text')).first()).toBeVisible({ timeout: STEP_TIMEOUT });
    if (await resume.isVisible()) await resume.tap();

    await expect(screen.getByTestId('focus_step_text')).toHaveText(STEP_1, { timeout: STEP_TIMEOUT });
    await expect(timer(screen)).toHaveAccessibleName(new RegExp(`of ${before + 5}( minutes left)?$`), { timeout: STEP_TIMEOUT });
  });
});
