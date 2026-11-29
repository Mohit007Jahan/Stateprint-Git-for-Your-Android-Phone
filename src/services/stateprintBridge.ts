import NativeStateprint from '../../specs/NativeStateprint';
import { normalizeBridgeError } from '../constants/errors';
import { recordProblem } from './diagnosticsRecorder';
import type {
  ActivityRecord,
  AppOpRecord,
  CapabilityReport,
  ComparisonReport,
  CreateSnapshotRequest,
  DiagnosticsReport,
  ExtendedTelemetry,
  ImportValidationResult,
  PackageInventoryPage,
  RestorePlan,
  RestoreReport,
  RuntimeStatus,
  SettingRecord,
  SnapshotDetail,
  SnapshotListResponse,
  SnapshotSummary,
} from '../types/stateprint';

function parseJsonResponse<T>(raw: string, context: string): T {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (typeof parsed !== 'object' || parsed === null) {
      throw new Error(`Invalid native payload structure for ${context}`);
    }
    return parsed as T;
  } catch (err) {
    const msg =
      err instanceof Error
        ? `${context}: ${err.message}`
        : `Failed to parse ${context}`;
    recordProblem({
      source: `Bridge:${context}`,
      code: 'VALIDATION_FAILED',
      message: msg,
    });
    throw normalizeBridgeError({
      code: 'VALIDATION_FAILED',
      message: msg,
    });
  }
}

async function callNative<T>(
  fn: () => Promise<T>,
  context = 'native',
): Promise<T> {
  try {
    return await fn();
  } catch (err) {
    const normalized = normalizeBridgeError(err);
    recordProblem({
      source: `Bridge:${context}`,
      code: normalized.code,
      message: normalized.message,
      stackTrace: err instanceof Error ? err.stack : null,
    });
    throw normalized;
  }
}

export const stateprintBridge = {
  async getRuntimeStatus(): Promise<RuntimeStatus> {
    const raw = await callNative(
      () => NativeStateprint.getRuntimeStatus(),
      'getRuntimeStatus',
    );
    return parseJsonResponse<RuntimeStatus>(raw, 'getRuntimeStatus');
  },

  async requestShizukuPermission(): Promise<RuntimeStatus> {
    const raw = await callNative(
      () => NativeStateprint.requestShizukuPermission(),
      'requestShizukuPermission',
    );
    return parseJsonResponse<RuntimeStatus>(raw, 'requestShizukuPermission');
  },

  async connectPrivilegedService(): Promise<RuntimeStatus> {
    const raw = await callNative(
      () => NativeStateprint.connectPrivilegedService(),
      'connectPrivilegedService',
    );
    return parseJsonResponse<RuntimeStatus>(raw, 'connectPrivilegedService');
  },

  async disconnectPrivilegedService(): Promise<void> {
    await callNative(
      () => NativeStateprint.disconnectPrivilegedService(),
      'disconnectPrivilegedService',
    );
  },

  async getCapabilityReport(): Promise<CapabilityReport> {
    const raw = await callNative(
      () => NativeStateprint.getCapabilityReport(),
      'getCapabilityReport',
    );
    return parseJsonResponse<CapabilityReport>(raw, 'getCapabilityReport');
  },

  async inspectSystemSettings(categoryId: string): Promise<{
    readonly schemaVersion: number;
    readonly settings: readonly SettingRecord[];
  }> {
    const raw = await callNative(
      () => NativeStateprint.inspectSystemSettings(categoryId),
      'inspectSystemSettings',
    );
    return parseJsonResponse(raw, 'inspectSystemSettings');
  },

  async inspectPackages(
    pageToken: string,
    pageSize: number,
  ): Promise<PackageInventoryPage> {
    const raw = await callNative(
      () => NativeStateprint.inspectPackages(pageToken, pageSize),
      'inspectPackages',
    );
    return parseJsonResponse<PackageInventoryPage>(raw, 'inspectPackages');
  },

  async inspectAppOps(packageName: string): Promise<{
    readonly schemaVersion: number;
    readonly packageName: string;
    readonly records: readonly AppOpRecord[];
  }> {
    const raw = await callNative(
      () => NativeStateprint.inspectAppOps(packageName),
      'inspectAppOps',
    );
    return parseJsonResponse(raw, 'inspectAppOps');
  },

  async createSnapshot(request: CreateSnapshotRequest): Promise<SnapshotDetail> {
    const raw = await callNative(
      () => NativeStateprint.createSnapshot(JSON.stringify(request)),
      'createSnapshot',
    );
    return parseJsonResponse<SnapshotDetail>(raw, 'createSnapshot');
  },

  async getSnapshot(snapshotId: string): Promise<SnapshotDetail> {
    const raw = await callNative(() => NativeStateprint.getSnapshot(snapshotId));
    return parseJsonResponse<SnapshotDetail>(raw, 'getSnapshot');
  },

  async listSnapshots(
    page: number,
    pageSize: number,
  ): Promise<SnapshotListResponse> {
    const raw = await callNative(() =>
      NativeStateprint.listSnapshots(page, pageSize),
    );
    return parseJsonResponse<SnapshotListResponse>(raw, 'listSnapshots');
  },

  async renameSnapshot(
    snapshotId: string,
    newName: string,
  ): Promise<SnapshotSummary> {
    const raw = await callNative(() =>
      NativeStateprint.renameSnapshot(snapshotId, newName),
    );
    return parseJsonResponse<SnapshotSummary>(raw, 'renameSnapshot');
  },

  async tagSnapshot(snapshotId: string, tag: string): Promise<SnapshotSummary> {
    const raw = await callNative(() =>
      NativeStateprint.tagSnapshot(snapshotId, tag),
    );
    return parseJsonResponse<SnapshotSummary>(raw, 'tagSnapshot');
  },

  async removeSnapshotTag(
    snapshotId: string,
    tag: string,
  ): Promise<SnapshotSummary> {
    const raw = await callNative(() =>
      NativeStateprint.removeSnapshotTag(snapshotId, tag),
    );
    return parseJsonResponse<SnapshotSummary>(raw, 'removeSnapshotTag');
  },

  async deleteSnapshot(snapshotId: string): Promise<{ readonly deleted: boolean }> {
    const raw = await callNative(() =>
      NativeStateprint.deleteSnapshot(snapshotId),
    );
    return parseJsonResponse(raw, 'deleteSnapshot');
  },

  async getActivityHistory(limit: number): Promise<{
    readonly schemaVersion: number;
    readonly items: readonly ActivityRecord[];
  }> {
    const raw = await callNative(() => NativeStateprint.getActivityHistory(limit));
    return parseJsonResponse(raw, 'getActivityHistory');
  },

  async compareSnapshots(
    snapshotAId: string,
    snapshotBId: string,
  ): Promise<ComparisonReport> {
    const raw = await callNative(
      () => NativeStateprint.compareSnapshots(snapshotAId, snapshotBId),
      'compareSnapshots',
    );
    return parseJsonResponse<ComparisonReport>(raw, 'compareSnapshots');
  },

  async compareSnapshotWithLive(snapshotId: string): Promise<ComparisonReport> {
    const raw = await callNative(
      () => NativeStateprint.compareSnapshotWithLive(snapshotId),
      'compareSnapshotWithLive',
    );
    return parseJsonResponse<ComparisonReport>(raw, 'compareSnapshotWithLive');
  },

  async exportMarkdownDiff(
    snapshotAId: string,
    snapshotBId: string,
  ): Promise<string> {
    return callNative(
      () => NativeStateprint.exportMarkdownDiff(snapshotAId, snapshotBId),
      'exportMarkdownDiff',
    );
  },

  async buildRestorePlan(
    snapshotId: string,
    selectedOperationIds: readonly string[],
  ): Promise<RestorePlan> {
    const raw = await callNative(
      () =>
        NativeStateprint.buildRestorePlan(
          snapshotId,
          JSON.stringify({ selectedOperationIds }),
        ),
      'buildRestorePlan',
    );
    return parseJsonResponse<RestorePlan>(raw, 'buildRestorePlan');
  },

  async buildPresetRestorePlan(presetId: string): Promise<RestorePlan> {
    const raw = await callNative(
      () => NativeStateprint.buildPresetRestorePlan(presetId),
      'buildPresetRestorePlan',
    );
    return parseJsonResponse<RestorePlan>(raw, 'buildPresetRestorePlan');
  },

  async executeRestore(
    planId: string,
    confirmationToken: string,
  ): Promise<RestoreReport> {
    const raw = await callNative(() =>
      NativeStateprint.executeRestore(planId, confirmationToken),
    );
    return parseJsonResponse<RestoreReport>(raw, 'executeRestore');
  },

  async getRestoreReport(sessionId: string): Promise<RestoreReport> {
    const raw = await callNative(() =>
      NativeStateprint.getRestoreReport(sessionId),
    );
    return parseJsonResponse<RestoreReport>(raw, 'getRestoreReport');
  },

  async getInterruptedRestoreSessions(): Promise<{
    readonly schemaVersion: number;
    readonly sessions: readonly RestoreReport[];
  }> {
    const raw = await callNative(() =>
      NativeStateprint.getInterruptedRestoreSessions(),
    );
    return parseJsonResponse(raw, 'getInterruptedRestoreSessions');
  },

  async cancelOperation(operationId: string): Promise<boolean> {
    return callNative(() => NativeStateprint.cancelOperation(operationId));
  },

  async pickExportDestination(suggestedFileName: string): Promise<string> {
    return callNative(() =>
      NativeStateprint.pickExportDestination(suggestedFileName),
    );
  },

  async exportSnapshot(
    snapshotId: string,
    destinationUri: string,
    password: string,
  ): Promise<{ readonly exportedBytes: number; readonly fileName: string }> {
    const raw = await callNative(() =>
      NativeStateprint.exportSnapshot(snapshotId, destinationUri, password),
    );
    return parseJsonResponse(raw, 'exportSnapshot');
  },

  async pickImportArchive(): Promise<string> {
    return callNative(() => NativeStateprint.pickImportArchive());
  },

  async validateImport(uri: string): Promise<ImportValidationResult> {
    const raw = await callNative(() => NativeStateprint.validateImport(uri));
    return parseJsonResponse<ImportValidationResult>(raw, 'validateImport');
  },

  async importSnapshot(
    uri: string,
    password: string,
  ): Promise<SnapshotSummary> {
    const raw = await callNative(() =>
      NativeStateprint.importSnapshot(uri, password),
    );
    return parseJsonResponse<SnapshotSummary>(raw, 'importSnapshot');
  },

  async getExtendedTelemetry(): Promise<ExtendedTelemetry> {
    const raw = await callNative(
      () => NativeStateprint.getExtendedTelemetry(),
      'getExtendedTelemetry',
    );
    return parseJsonResponse<ExtendedTelemetry>(raw, 'getExtendedTelemetry');
  },

  async pruneSafetySnapshots(
    keepLatestCount: number,
  ): Promise<{ readonly prunedCount: number }> {
    const raw = await callNative(
      () => NativeStateprint.pruneSafetySnapshots(keepLatestCount),
      'pruneSafetySnapshots',
    );
    return parseJsonResponse(raw, 'pruneSafetySnapshots');
  },

  async authenticateBiometric(reason: string): Promise<boolean> {
    return callNative(
      () => NativeStateprint.authenticateBiometric(reason),
      'authenticateBiometric',
    );
  },

  async getUiPreferences(): Promise<{
    readonly themeMode: 'system' | 'light' | 'dark';
    readonly onboardingCompleted: boolean;
    readonly biometricLockEnabled?: boolean;
    readonly defaultCategories: readonly ('SYSTEM_SETTINGS' | 'PACKAGES' | 'APP_OPS')[];
  }> {
    const raw = await callNative(() => NativeStateprint.getUiPreferences());
    return parseJsonResponse(raw, 'getUiPreferences');
  },

  async setUiPreferences(prefs: {
    readonly themeMode: 'system' | 'light' | 'dark';
    readonly onboardingCompleted: boolean;
    readonly biometricLockEnabled?: boolean;
    readonly defaultCategories: readonly ('SYSTEM_SETTINGS' | 'PACKAGES' | 'APP_OPS')[];
  }): Promise<void> {
    await callNative(() =>
      NativeStateprint.setUiPreferences(JSON.stringify(prefs)),
    );
  },

  async getDiagnosticsReport(): Promise<DiagnosticsReport> {
    const raw = await callNative(() => NativeStateprint.getDiagnosticsReport());
    return parseJsonResponse<DiagnosticsReport>(raw, 'getDiagnosticsReport');
  },

  async clearAllLocalData(): Promise<boolean> {
    return callNative(() => NativeStateprint.clearAllLocalData());
  },
};
