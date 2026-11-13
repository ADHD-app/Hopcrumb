import type { E2EConfig } from 'e2e';
import { mobile } from '@e2e-dev/mobile';
import { claudeCode } from '@e2e-dev/acp';

// Toolchain check against the built-in Settings app, so the e2e + agent-device
// setup can be verified before the real app exists:
//   npx e2e run --config e2e.toolchain.config.ts --target android   (or ios)
export default {
  projectId: 'adhd-app-e2e-toolchain',
  tests: ['toolchain/**/*.e2e.ts'],
  output: '.e2e/toolchain',
  targets: [
    { name: 'android', engine: mobile({ platform: 'android', device: process.env.E2E_ANDROID_DEVICE }), app: { bundleId: 'com.android.settings' } },
    { name: 'ios', engine: mobile({ platform: 'ios', device: process.env.E2E_IOS_DEVICE }), app: { bundleId: 'Settings' } },
  ],
  // Used only by toolchain/agent.e2e.ts (E2E_AGENT_SMOKE=1): runs on the local Claude Code login over ACP.
  agents: { default: { executor: claudeCode({ model: 'sonnet' }) } },
  workers: 1,
  timeout: 180_000,
} satisfies E2EConfig;
