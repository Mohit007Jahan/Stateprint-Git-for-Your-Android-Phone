import 'react-native-gesture-handler/jestSetup';

jest.mock(
  'react-native-safe-area-context',
  () => require('react-native-safe-area-context/jest/mock').default,
);

jest.mock('../../specs/NativeStateprint', () => ({
  __esModule: true,
  default: {
    getRuntimeStatus: jest.fn(() =>
      Promise.resolve(
        JSON.stringify({
          schemaVersion: 1,
          appVersion: '1.0',
          versionCode: 1,
          applicationId: 'dev.stateprint.android',
          deviceProfile: {
            manufacturer: 'Google',
            model: 'Pixel 6',
            deviceProduct: 'oriole',
            androidRelease: '14',
            sdkLevel: 34,
            compatibilitySignature: 'Google:Pixel 6:API34',
          },
          shizuku: {
            state: 'NOT_CHECKED',
            installed: false,
            running: false,
            binderConnected: false,
            permissionGranted: false,
            executionUid: 10123,
            identity: 'NORMAL_APP',
            serverVersion: -1,
            suiActive: false,
            serviceReady: false,
          },
        }),
      ),
    ),
    listSnapshots: jest.fn(() =>
      Promise.resolve(
        JSON.stringify({
          schemaVersion: 1,
          items: [],
          totalCount: 0,
          incompleteCount: 0,
        }),
      ),
    ),
    getActivityHistory: jest.fn(() =>
      Promise.resolve(
        JSON.stringify({
          schemaVersion: 1,
          items: [],
        }),
      ),
    ),
    getInterruptedRestoreSessions: jest.fn(() =>
      Promise.resolve(
        JSON.stringify({
          schemaVersion: 1,
          sessions: [],
        }),
      ),
    ),
    getCapabilityReport: jest.fn(() =>
      Promise.resolve(
        JSON.stringify({
          schemaVersion: 1,
          inspectedAt: 1700000000000,
          executionUid: 10123,
          executionIdentity: 'NORMAL_APP',
          capabilities: [],
        }),
      ),
    ),
    getUiPreferences: jest.fn(() =>
      Promise.resolve(
        JSON.stringify({
          themeMode: 'system',
          onboardingCompleted: false,
          defaultCategories: ['SYSTEM_SETTINGS', 'PACKAGES'],
        }),
      ),
    ),
    setUiPreferences: jest.fn(() => Promise.resolve()),
    compareSnapshots: jest.fn(),
    compareSnapshotWithLive: jest.fn(),
    exportMarkdownDiff: jest.fn(() => Promise.resolve('# Stateprint Diff Changelog')),
    buildRestorePlan: jest.fn(),
    buildPresetRestorePlan: jest.fn(),
    getExtendedTelemetry: jest.fn(() =>
      Promise.resolve(
        JSON.stringify({
          schemaVersion: 1,
          buildFingerprint: 'google/oriole/oriole:14/test',
          securityPatch: '2026-11-05',
          androidRelease: '14',
          sdkLevel: 34,
          defaultLauncher: 'com.google.android.apps.nexuslauncher',
          defaultBrowser: 'com.android.chrome',
          enabledInputMethods: 'com.google.android.inputmethod.latin/.LatinIME',
          enabledAccessibilityServices: 'None',
        }),
      ),
    ),
    pruneSafetySnapshots: jest.fn(() =>
      Promise.resolve(JSON.stringify({ prunedCount: 0 })),
    ),
    authenticateBiometric: jest.fn(() => Promise.resolve(true)),
    addListener: jest.fn(),
    removeListeners: jest.fn(),
  },
}));
