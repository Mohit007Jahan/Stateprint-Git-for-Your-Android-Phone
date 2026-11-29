import type { NavigatorScreenParams } from '@react-navigation/native';

export type MainTabParamList = {
  Home: undefined;
  History: undefined;
  Compare: { snapshotAId?: string; snapshotBId?: string } | undefined;
  Device: undefined;
  Settings: undefined;
};

export type RootStackParamList = {
  Splash: undefined;
  Onboarding: undefined;
  MainTabs: NavigatorScreenParams<MainTabParamList> | undefined;
  Connection: undefined;
  CreateSnapshot: undefined;
  CaptureProgress: {
    operationId: string;
    name: string;
    description: string;
    categories: ('SYSTEM_SETTINGS' | 'PACKAGES' | 'APP_OPS')[];
    selectedAppOpsPackages: string[];
    tags: string[];
  };
  SnapshotDetail: { snapshotId: string };
  RestorePreview: {
    snapshotId?: string;
    presetId?: string;
    preselectedSettingIds?: readonly string[];
  };
  RestoreExecution: {
    planId: string;
    confirmationToken: string;
    targetSnapshotName: string;
  };
  RestoreReport: { sessionId: string };
  AppOps: { packageName?: string } | undefined;
  ExportImport: { snapshotId?: string } | undefined;
  Privacy: undefined;
  Diagnostics: undefined;
  UserGuide: undefined;
  AboutLicenses: undefined;
};
