import type { TurboModule } from 'react-native';
import { TurboModuleRegistry } from 'react-native';

/**
 * Typed React Native TurboModule contract for Stateprint.
 * Complex payloads are exchanged as versioned JSON strings (schemaVersion: 1)
 * and parsed/validated strictly on both TypeScript and Kotlin sides.
 */
export interface Spec extends TurboModule {
  // Runtime, Shizuku & Capability
  getRuntimeStatus(): Promise<string>;
  requestShizukuPermission(): Promise<string>;
  connectPrivilegedService(): Promise<string>;
  disconnectPrivilegedService(): Promise<void>;
  getCapabilityReport(): Promise<string>;

  // Configuration Inspection
  inspectSystemSettings(categoryId: string): Promise<string>;
  inspectPackages(pageToken: string, pageSize: number): Promise<string>;
  inspectAppOps(packageName: string): Promise<string>;

  // Snapshot Management & History
  createSnapshot(requestJson: string): Promise<string>;
  getSnapshot(snapshotId: string): Promise<string>;
  listSnapshots(page: number, pageSize: number): Promise<string>;
  renameSnapshot(snapshotId: string, newName: string): Promise<string>;
  tagSnapshot(snapshotId: string, tag: string): Promise<string>;
  removeSnapshotTag(snapshotId: string, tag: string): Promise<string>;
  deleteSnapshot(snapshotId: string): Promise<string>;
  getActivityHistory(limit: number): Promise<string>;

  // Comparison & Live Device Diff
  compareSnapshots(snapshotAId: string, snapshotBId: string): Promise<string>;
  compareSnapshotWithLive(snapshotId: string): Promise<string>;
  exportMarkdownDiff(snapshotAId: string, snapshotBId: string): Promise<string>;

  // Safe Restore Engine & Curated Presets
  buildRestorePlan(snapshotId: string, selectionJson: string): Promise<string>;
  buildPresetRestorePlan(presetId: string): Promise<string>;
  executeRestore(planId: string, confirmationToken: string): Promise<string>;
  getRestoreReport(sessionId: string): Promise<string>;
  getInterruptedRestoreSessions(): Promise<string>;
  cancelOperation(operationId: string): Promise<boolean>;

  // Extended Telemetry, Maintenance & Biometric App Lock
  getExtendedTelemetry(): Promise<string>;
  pruneSafetySnapshots(keepLatestCount: number): Promise<string>;
  authenticateBiometric(reason: string): Promise<boolean>;

  // Encrypted Export / Import (Android SAF URIs)
  pickExportDestination(suggestedFileName: string): Promise<string>;
  exportSnapshot(
    snapshotId: string,
    destinationUri: string,
    password: string,
  ): Promise<string>;
  pickImportArchive(): Promise<string>;
  validateImport(uri: string): Promise<string>;
  importSnapshot(uri: string, password: string): Promise<string>;

  // Diagnostics, UI Preferences & Local Data Management
  getUiPreferences(): Promise<string>;
  setUiPreferences(prefsJson: string): Promise<void>;
  getDiagnosticsReport(): Promise<string>;
  clearAllLocalData(): Promise<boolean>;

  // NativeEventEmitter contract
  addListener(eventName: string): void;
  removeListeners(count: number): void;
}

export default TurboModuleRegistry.getEnforcing<Spec>('NativeStateprint');
