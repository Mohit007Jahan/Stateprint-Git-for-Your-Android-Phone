export type StateprintErrorCode =
  | 'SHIZUKU_NOT_INSTALLED'
  | 'SHIZUKU_NOT_RUNNING'
  | 'SHIZUKU_PERMISSION_DENIED'
  | 'SHIZUKU_BINDER_DEAD'
  | 'USER_SERVICE_UNAVAILABLE'
  | 'PRIVILEGE_INSUFFICIENT'
  | 'CAPABILITY_UNAVAILABLE'
  | 'UNSUPPORTED_ANDROID_VERSION'
  | 'OEM_RESTRICTION'
  | 'INVALID_ARGUMENT'
  | 'VALIDATION_FAILED'
  | 'CONCURRENT_MODIFICATION'
  | 'OPERATION_TIMEOUT'
  | 'OPERATION_FAILED'
  | 'VERIFICATION_FAILED'
  | 'ENCRYPTION_ERROR'
  | 'DATABASE_ERROR'
  | 'IMPORT_INVALID'
  | 'RESTORE_INTERRUPTED'
  | 'ROLLBACK_INCOMPLETE';

export type ShizukuConnectionState =
  | 'NOT_CHECKED'
  | 'SHIZUKU_NOT_INSTALLED'
  | 'SHIZUKU_STOPPED'
  | 'BINDER_UNAVAILABLE'
  | 'PERMISSION_REQUIRED'
  | 'PERMISSION_REQUESTING'
  | 'PERMISSION_DENIED'
  | 'CONNECTED_SHELL'
  | 'CONNECTED_ROOT'
  | 'SERVICE_STARTING'
  | 'SERVICE_READY'
  | 'SERVICE_DISCONNECTED'
  | 'UNSUPPORTED_VERSION'
  | 'ERROR';

export type ExecutionIdentity =
  | 'NORMAL_APP'
  | 'SHELL'
  | 'ROOT'
  | 'UNSUPPORTED';

export type RiskLevel =
  | 'SAFE_READ'
  | 'LOW'
  | 'MODERATE'
  | 'HIGH'
  | 'BLOCKED';

export type CaptureStatus =
  | 'CAPTURED'
  | 'UNAVAILABLE'
  | 'UNSUPPORTED'
  | 'FAILED'
  | 'NOT_SELECTED';

export type SnapshotCategory =
  | 'SYSTEM_SETTINGS'
  | 'PACKAGES'
  | 'APP_OPS';

export type SettingNamespace = 'global' | 'system' | 'secure';
export type SettingValueType = 'FLOAT' | 'INTEGER' | 'STRING' | 'BOOLEAN';

export type AppOpMode =
  | 'ALLOWED'
  | 'IGNORED'
  | 'DENIED'
  | 'DEFAULT'
  | 'FOREGROUND'
  | 'UNKNOWN'
  | 'UNAVAILABLE';

export type DiffChangeType =
  | 'ADDED'
  | 'REMOVED'
  | 'MODIFIED'
  | 'UNCHANGED'
  | 'UNSUPPORTED'
  | 'UNKNOWN'
  | 'NOT_CAPTURED';

export type RestoreSessionStatus =
  | 'PREPARING'
  | 'VALIDATING'
  | 'SAFETY_SNAPSHOT_CREATED'
  | 'EXECUTING'
  | 'VERIFYING'
  | 'COMPLETED'
  | 'PARTIALLY_COMPLETED'
  | 'FAILED'
  | 'RECOVERY_REQUIRED'
  | 'COMPENSATING'
  | 'COMPENSATED'
  | 'COMPENSATION_FAILED'
  | 'CANCELLED';

export type RestoreOperationStatus =
  | 'PENDING'
  | 'SKIPPED'
  | 'CONFLICT_DETECTED'
  | 'APPLIED'
  | 'VERIFIED'
  | 'FAILED'
  | 'COMPENSATED'
  | 'COMPENSATION_FAILED';

export type ParentLineageStatus = 'LINKED' | 'ROOT' | 'PARENT_UNAVAILABLE';

export interface DeviceProfile {
  readonly manufacturer: string;
  readonly model: string;
  readonly deviceProduct: string;
  readonly androidRelease: string;
  readonly sdkLevel: number;
  readonly compatibilitySignature: string;
}

export interface ShizukuStatus {
  readonly state: ShizukuConnectionState;
  readonly installed: boolean;
  readonly running: boolean;
  readonly binderConnected: boolean;
  readonly permissionGranted: boolean;
  readonly executionUid: number;
  readonly identity: ExecutionIdentity;
  readonly serverVersion: number;
  readonly suiActive: boolean;
  readonly serviceReady: boolean;
  readonly lastErrorCode?: StateprintErrorCode;
  readonly lastErrorMessage?: string;
}

export interface RuntimeStatus {
  readonly schemaVersion: number;
  readonly appVersion: string;
  readonly versionCode: number;
  readonly applicationId: string;
  readonly deviceProfile: DeviceProfile;
  readonly shizuku: ShizukuStatus;
}

export interface Capability {
  readonly id: string;
  readonly name: string;
  readonly category: string;
  readonly available: boolean;
  readonly readable: boolean;
  readonly writable: boolean;
  readonly restorable: boolean;
  readonly executionIdentity: ExecutionIdentity;
  readonly minimumAndroidVersion: number;
  readonly maximumAndroidVersion: number | null;
  readonly tested: boolean;
  readonly reason: string;
  readonly riskLevel: RiskLevel;
  readonly requiredPermission: string;
}

export interface CapabilityReport {
  readonly schemaVersion: number;
  readonly inspectedAt: number;
  readonly executionUid: number;
  readonly executionIdentity: ExecutionIdentity;
  readonly capabilities: readonly Capability[];
}

export interface SettingRecord {
  readonly id: string;
  readonly label: string;
  readonly namespace: SettingNamespace;
  readonly key: string;
  readonly valueType: SettingValueType;
  readonly normalizedValue: string | null;
  readonly rawValue: string | null;
  readonly unit: string;
  readonly captureStatus: CaptureStatus;
  readonly readable: boolean;
  readonly writable: boolean;
  readonly restorable: boolean;
  readonly reason?: string;
}

export interface PackageRecord {
  readonly packageName: string;
  readonly label: string;
  readonly versionName: string;
  readonly versionCode: number;
  readonly isSystemApp: boolean;
  readonly enabled: boolean;
  readonly installedForCurrentUser: boolean;
  readonly protectedPackage: boolean;
  readonly protectionReason?: string;
  readonly captureStatus: CaptureStatus;
  readonly grantedDangerousPermissions?: readonly string[];
}

export interface ExtendedTelemetry {
  readonly schemaVersion: number;
  readonly buildFingerprint: string;
  readonly securityPatch: string;
  readonly androidRelease: string;
  readonly sdkLevel: number;
  readonly defaultLauncher: string;
  readonly defaultBrowser: string;
  readonly enabledInputMethods: string;
  readonly enabledAccessibilityServices: string;
}

export interface PackageInventoryPage {
  readonly schemaVersion: number;
  readonly packages: readonly PackageRecord[];
  readonly nextCursor: string | null;
  readonly totalObserved: number;
  readonly complete: boolean;
  readonly warning?: string;
}

export interface AppOpRecord {
  readonly packageName: string;
  readonly operationId: string;
  readonly mode: AppOpMode;
  readonly rawMode: string;
  readonly captureStatus: CaptureStatus;
  readonly observedAt: number;
  readonly source: string;
  readonly compatibilityNote?: string;
}

export interface CategoryCoverage {
  readonly category: SnapshotCategory;
  readonly captureStatus: CaptureStatus;
  readonly recordCount: number;
  readonly categoryHash: string;
  readonly errorCode?: StateprintErrorCode;
  readonly message?: string;
}

export interface SnapshotSummary {
  readonly id: string;
  readonly name: string;
  readonly description: string;
  readonly createdAt: number;
  readonly parentSnapshotId: string | null;
  readonly parentStatus: ParentLineageStatus;
  readonly schemaVersion: number;
  readonly applicationVersion: string;
  readonly complete: boolean;
  readonly snapshotHash: string;
  readonly tags: readonly string[];
  readonly categoryCoverage: readonly CategoryCoverage[];
  readonly createdByRestoreSessionId: string | null;
  readonly deviceSdkLevel?: number;
  readonly androidRelease?: string;
}

export interface SnapshotDetail {
  readonly schemaVersion: number;
  readonly snapshot: SnapshotSummary;
  readonly deviceProfile: DeviceProfile;
  readonly settings: readonly SettingRecord[];
  readonly packages: readonly PackageRecord[];
  readonly appOps: readonly AppOpRecord[];
  readonly decryptionError?: string;
}

export interface SnapshotListResponse {
  readonly schemaVersion: number;
  readonly items: readonly SnapshotSummary[];
  readonly totalCount: number;
  readonly incompleteCount: number;
}

export interface CreateSnapshotRequest {
  readonly operationId?: string;
  readonly name: string;
  readonly description: string;
  readonly categories: readonly SnapshotCategory[];
  readonly selectedAppOpsPackages: readonly string[];
  readonly tags: readonly string[];
}

export interface DiffEntry {
  readonly id: string;
  readonly category: SnapshotCategory;
  readonly recordIdentifier: string;
  readonly label: string;
  readonly changeType: DiffChangeType;
  readonly previousValue: string | null;
  readonly currentValue: string | null;
  readonly restorable: boolean;
  readonly warning?: string;
  readonly reason?: string;
}

export interface DiffSummary {
  readonly added: number;
  readonly removed: number;
  readonly modified: number;
  readonly unchanged: number;
  readonly unsupported: number;
  readonly unknown: number;
  readonly notCaptured: number;
}

export interface ComparisonReport {
  readonly schemaVersion: number;
  readonly snapshotAId: string;
  readonly snapshotBId: string;
  readonly snapshotAName: string;
  readonly snapshotBName: string;
  readonly identical: boolean;
  readonly summary: DiffSummary;
  readonly entries: readonly DiffEntry[];
}

export interface RestorePlanEntry {
  readonly operationId: string;
  readonly settingId: string;
  readonly label: string;
  readonly namespace: SettingNamespace;
  readonly key: string;
  readonly currentValue: string | null;
  readonly targetValue: string | null;
  readonly eligible: boolean;
  readonly selectedByDefault: boolean;
  readonly conflictDetected: boolean;
  readonly reason: string;
  readonly warning?: string;
}

export interface RestorePlan {
  readonly schemaVersion: number;
  readonly planId: string;
  readonly confirmationToken: string;
  readonly targetSnapshotId: string;
  readonly targetSnapshotName: string;
  readonly compatibleDevice: boolean;
  readonly compatibilityMessage: string;
  readonly safetySnapshotRequired: boolean;
  readonly entries: readonly RestorePlanEntry[];
}

export interface RestoreOperationRecord {
  readonly operationId: string;
  readonly settingKey: string;
  readonly label: string;
  readonly previousValue: string | null;
  readonly targetValue: string | null;
  readonly finalValue: string | null;
  readonly privilegeUid: number;
  readonly executionResult: RestoreOperationStatus;
  readonly verificationResult: string;
  readonly compensationResult: string;
  readonly errorCode?: StateprintErrorCode;
  readonly errorMessage?: string;
  readonly updatedAt: number;
}

export interface RestoreReport {
  readonly schemaVersion: number;
  readonly sessionId: string;
  readonly targetSnapshotId: string;
  readonly safetySnapshotId: string | null;
  readonly status: RestoreSessionStatus;
  readonly startedAt: number;
  readonly completedAt: number | null;
  readonly operations: readonly RestoreOperationRecord[];
  readonly summaryMessage: string;
}

export interface ActivityRecord {
  readonly id: string;
  readonly timestamp: number;
  readonly type: string;
  readonly title: string;
  readonly status: string;
  readonly relatedSnapshotId: string | null;
  readonly relatedSessionId: string | null;
  readonly details: string;
}

export interface ImportValidationResult {
  readonly schemaVersion: number;
  readonly valid: boolean;
  readonly archiveFormatVersion: number;
  readonly snapshotId: string | null;
  readonly snapshotName: string | null;
  readonly sourceDeviceLabel: string | null;
  readonly categories: readonly SnapshotCategory[];
  readonly duplicateSnapshotExists: boolean;
  readonly deviceCompatible: boolean;
  readonly warnings: readonly string[];
  readonly errorMessage?: string;
}

export interface NativeDiagnosticEvent {
  readonly timestamp: number;
  readonly level: string;
  readonly source: string;
  readonly code: string;
  readonly message: string;
  readonly stackTrace?: string | null;
}

export interface DiagnosticsReport {
  readonly schemaVersion: number;
  readonly appVersion: string;
  readonly sdkLevel: number;
  readonly processUid: number;
  readonly keystoreAvailable: boolean;
  readonly databaseSchemaVersion: number;
  readonly snapshotCount: number;
  readonly interruptedRestoreCount: number;
  readonly nativeEvents?: readonly NativeDiagnosticEvent[];
}

export interface StateprintBridgeError {
  readonly code: StateprintErrorCode;
  readonly message: string;
  readonly userFriendlyMessage: string;
}

export interface CaptureProgressEvent {
  readonly operationId: string;
  readonly category: SnapshotCategory;
  readonly status: string;
  readonly completedSteps: number;
  readonly totalSteps: number;
  readonly message: string;
}

export interface RestoreProgressEvent {
  readonly sessionId: string;
  readonly operationId: string;
  readonly settingKey: string;
  readonly status: RestoreSessionStatus;
  readonly completedCount: number;
  readonly totalCount: number;
  readonly message: string;
}
