import type { E2EConfig } from 'e2e';
import { mobile } from '@e2e-dev/mobile';
import { claudeCode } from '@e2e-dev/acp';

// applicationId (Android) and bundle identifier (iOS) of the app under test.
// The engine installs nothing by itself: build and install the app first
// (./gradlew :androidApp:installDebug, or run iosApp from Xcode), or set
// E2E_ANDROID_APK / E2E_IOS_APP and call device.installApp() in a test.
// Android: agent-device resolves the launcher activity (app.hopcrumb.MainActivity)
// from the package, so only the package is needed. Debug builds carry the
// applicationIdSuffix ".debug" (plan §0.5); set E2E_ANDROID_RELEASE=1 to test a release build.
const androidId = process.env.E2E_ANDROID_RELEASE ? 'app.hopcrumb' : 'app.hopcrumb.debug';
// iOS Debug builds use app.hopcrumb.debug too (iosApp/project.yml); E2E_IOS_RELEASE=1 tests a Release build.
const iosId = process.env.E2E_IOS_RELEASE ? 'app.hopcrumb' : 'app.hopcrumb.debug';

export default {
  projectId: 'hopcrumb-e2e',
  tests: ['tests/**/*.e2e.ts'],
  targets: [
    {
      name: 'android',
      // E2E_ANDROID_DEVICE: an emulator serial (emulator-5554) or a USB phone's name
      // as `npx agent-device devices --platform android` lists it. Unset = any booted device.
      engine: mobile({ platform: 'android', device: process.env.E2E_ANDROID_DEVICE }),
      app: { bundleId: androidId, appPath: process.env.E2E_ANDROID_APK },
    },
    {
      name: 'ios',
      // E2E_IOS_DEVICE: a simulator name/UDID or a connected iPhone's name. Defaults to the project simulator so a
      // run never lands on a paired phone by accident (a connected iPhone counts as "booted" for agent-device).
      engine: mobile({ platform: 'ios', device: process.env.E2E_IOS_DEVICE ?? 'Hopcrumb iPhone 17' }),
      app: { bundleId: iosId, appPath: process.env.E2E_IOS_APP },
    },
  ],
  // Agent steps (agent.act / agent.assert) run on your local Claude Code login over ACP:
  // no API key. Deterministic locator tests never call it, so CI needs no key or login.
  agents: { default: { executor: claudeCode({ model: 'sonnet' }) } },
  workers: 1,
  timeout: 180_000,
} satisfies E2EConfig;
