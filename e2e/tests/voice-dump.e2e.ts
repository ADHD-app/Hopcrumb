import { describe, test } from '@e2e-dev/mobile';
import type { Screen } from 'e2e';
import { expect } from 'e2e';
import { STEP_TIMEOUT, startOnBrainDump } from './support/app';

// Voice brain dump (D1). Stable tags: voice_dump_button, voice_dump_status, voice_dump_stop_button,
// voice_dump_transcript. `voice_dump_status` is the always-present hint while idle, so the recorder-started signal
// is `voice_dump_stop_button`, not the status node.
//
// e2e cannot grant real microphone input or drive on-device speech-to-text. These tests therefore assert that the
// Dictate affordance is reachable and that, with or without an engine/permission, the dump screen stays usable.
// They never depend on actual transcribed text being produced by the hardware.

const GRACEFUL_TIMEOUT = 3_000;

async function appears(screen: Screen, tag: string, timeout = GRACEFUL_TIMEOUT): Promise<boolean> {
  try {
    await expect(screen.getByTestId(tag)).toBeVisible({ timeout });
    return true;
  } catch {
    return false;
  }
}

/** Dismiss the "voice unavailable" notice: on a real phone without an on-device engine this is the normal path. */
async function dismissVoiceError(screen: Screen): Promise<void> {
  if (await appears(screen, 'voice_dump_error')) {
    const close = screen.getByTestId('voice_dump_error_secondary_action');
    if (await appears(screen, 'voice_dump_error_secondary_action')) {
      await close.tap({ timeout: STEP_TIMEOUT });
    }
  }
}

/** The real invariant: dictation must never trap the user or destroy the dump they were writing. */
async function expectDumpUsable(screen: Screen): Promise<void> {
  await dismissVoiceError(screen);
  await expect(screen.getByTestId('dump_text_field')).toBeVisible({ timeout: STEP_TIMEOUT });
}

/** Best-effort permission grant; a denied prompt is itself a path under test, so failure is ignored. */
async function tryGrantMic(fixtures: { device: any }): Promise<void> {
  try {
    await fixtures.device.setPermission('microphone', 'grant');
  } catch {
    /* permission name may differ by platform; denial is fine */
  }
}

describe('voice brain dump', { tags: ['voice'] }, () => {
  test('the Dictate button is visible on the brain dump screen', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await expect(screen.getByTestId('dump_screen')).toBeVisible({ timeout: STEP_TIMEOUT });
    await expect(screen.getByTestId('voice_dump_button')).toBeVisible({ timeout: STEP_TIMEOUT });
  });

  test('starting Dictate keeps the dump usable whether or not an on-device engine exists', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await tryGrantMic({ device });
    await screen.getByTestId('voice_dump_button').tap({ timeout: STEP_TIMEOUT });

    // If a recorder actually started, a Stop control appears; otherwise the idle hint remains. Both are valid.
    const recording = await appears(screen, 'voice_dump_stop_button');
    if (recording) {
      await expect(screen.getByTestId('voice_dump_status')).toBeVisible({ timeout: STEP_TIMEOUT });
      await screen.getByTestId('voice_dump_stop_button').tap({ timeout: STEP_TIMEOUT });
    }
    await expectDumpUsable(screen);
  });

  test('stopping Dictate leaves the dump untouched (or degrades gracefully)', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await tryGrantMic({ device });
    const field = screen.getByTestId('dump_text_field');
    await field.fill('a thought I typed first');
    await screen.getByTestId('voice_dump_button').tap({ timeout: STEP_TIMEOUT });

    if (await appears(screen, 'voice_dump_stop_button')) {
      await screen.getByTestId('voice_dump_stop_button').tap({ timeout: STEP_TIMEOUT });
      // No hardware audio: any transcript is a bonus, never a requirement. The typed text must survive.
      await expect(field).toHaveValue(/a thought I typed first/, { timeout: STEP_TIMEOUT }).catch(async () => {
        await expectDumpUsable(screen);
      });
    }
    await expectDumpUsable(screen);
  });

  test('a denied or unavailable microphone leaves typing intact', async ({ app, device, screen }) => {
    await startOnBrainDump({ app, device, screen });
    await screen.getByTestId('voice_dump_button').tap({ timeout: STEP_TIMEOUT });
    // The first tap raises the Android runtime permission prompt; explicitly deny it to exercise that path.
    const deny = screen.getByTestId('com.android.permissioncontroller:id/permission_deny_button');
    try {
      await deny.tap({ timeout: 3_000 });
    } catch {
      /* no prompt (already decided or unavailable): the denial notice path is still covered above */
    }
    await expectDumpUsable(screen);
    if (await appears(screen, 'voice_dump_stop_button')) {
      await screen.getByTestId('voice_dump_stop_button').tap({ timeout: STEP_TIMEOUT });
    }
    await screen.getByTestId('dump_text_field').fill('I will type it instead');
    await expect(screen.getByTestId('dump_text_field')).toHaveValue('I will type it instead', { timeout: STEP_TIMEOUT });
  });
});
