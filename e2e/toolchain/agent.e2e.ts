import { test } from '@e2e-dev/mobile';
import { expect } from 'e2e';

// Optional: proves agent steps run on Claude Code over ACP (uses your `claude` login, no API key).
//   E2E_AGENT_SMOKE=1 npx e2e run --config e2e.toolchain.config.ts --target android toolchain/agent.e2e.ts
const skip = process.env.E2E_AGENT_SMOKE === '1' ? false : 'set E2E_AGENT_SMOKE=1 to run the Claude Code agent check';

test('agent opens About phone via Claude Code', { skip, platforms: ['android'] }, async ({ app, agent, screen }) => {
  await app.open();
  await agent.act('scroll down and open "About emulated device" (or "About phone")');
  await expect(screen.getByText(/^(Device name|Model)/).first()).toBeVisible({ timeout: 30_000 });
  await agent.assert('the About screen for the device is shown');
});
