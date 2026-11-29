package dev.stateprint.android.domain.model

enum class StateprintErrorCode {
  SHIZUKU_NOT_INSTALLED,
  SHIZUKU_NOT_RUNNING,
  SHIZUKU_PERMISSION_DENIED,
  SHIZUKU_BINDER_DEAD,
  USER_SERVICE_UNAVAILABLE,
  PRIVILEGE_INSUFFICIENT,
  CAPABILITY_UNAVAILABLE,
  UNSUPPORTED_ANDROID_VERSION,
  OEM_RESTRICTION,
  INVALID_ARGUMENT,
  VALIDATION_FAILED,
  CONCURRENT_MODIFICATION,
  OPERATION_TIMEOUT,
  OPERATION_FAILED,
  VERIFICATION_FAILED,
  ENCRYPTION_ERROR,
  DATABASE_ERROR,
  IMPORT_INVALID,
  RESTORE_INTERRUPTED,
  ROLLBACK_INCOMPLETE,
}

class StateprintException(
    val code: StateprintErrorCode,
    override val message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

enum class ShizukuConnectionState {
  NOT_CHECKED,
  SHIZUKU_NOT_INSTALLED,
  SHIZUKU_STOPPED,
  BINDER_UNAVAILABLE,
  PERMISSION_REQUIRED,
  PERMISSION_REQUESTING,
  PERMISSION_DENIED,
  CONNECTED_SHELL,
  CONNECTED_ROOT,
  SERVICE_STARTING,
  SERVICE_READY,
  SERVICE_DISCONNECTED,
  UNSUPPORTED_VERSION,
  ERROR,
}

enum class ExecutionIdentity {
  NORMAL_APP,
  SHELL,
  ROOT,
  UNSUPPORTED,
}

enum class RiskLevel {
  SAFE_READ,
  LOW,
  MODERATE,
  HIGH,
  BLOCKED,
}

enum class CaptureStatus {
  CAPTURED,
  UNAVAILABLE,
  UNSUPPORTED,
  FAILED,
  NOT_SELECTED,
}

enum class SnapshotCategory {
  SYSTEM_SETTINGS,
  PACKAGES,
  APP_OPS,
}

enum class SettingNamespace(val androidName: String) {
  GLOBAL("global"),
  SYSTEM("system"),
  SECURE("secure");

  companion object {
    fun fromWire(value: String): SettingNamespace? =
        entries.firstOrNull { it.androidName.equals(value, ignoreCase = true) }
  }
}

enum class SettingValueType {
  FLOAT,
  INTEGER,
  STRING,
  BOOLEAN,
}

enum class AppOpMode {
  ALLOWED,
  IGNORED,
  DENIED,
  DEFAULT,
  FOREGROUND,
  UNKNOWN,
  UNAVAILABLE,
}

enum class DiffChangeType {
  ADDED,
  REMOVED,
  MODIFIED,
  UNCHANGED,
  UNSUPPORTED,
  UNKNOWN,
  NOT_CAPTURED,
}

enum class RestoreSessionStatus {
  PREPARING,
  VALIDATING,
  SAFETY_SNAPSHOT_CREATED,
  EXECUTING,
  VERIFYING,
  COMPLETED,
  PARTIALLY_COMPLETED,
  FAILED,
  RECOVERY_REQUIRED,
  COMPENSATING,
  COMPENSATED,
  COMPENSATION_FAILED,
  CANCELLED,
}

enum class RestoreOperationStatus {
  PENDING,
  SKIPPED,
  CONFLICT_DETECTED,
  APPLIED,
  VERIFIED,
  FAILED,
  COMPENSATED,
  COMPENSATION_FAILED,
}

enum class ParentLineageStatus {
  LINKED,
  ROOT,
  PARENT_UNAVAILABLE,
}

enum class ActivityType {
  SNAPSHOT_CREATED,
  SNAPSHOT_RENAMED,
  SNAPSHOT_DELETED,
  RESTORE_STARTED,
  RESTORE_COMPLETED,
  RESTORE_FAILED,
  RESTORE_COMPENSATED,
  EXPORT_CREATED,
  IMPORT_COMPLETED,
}

data class DeviceProfile(
    val manufacturer: String,
    val model: String,
    val deviceProduct: String,
    val androidRelease: String,
    val sdkLevel: Int,
    val compatibilitySignature: String,
)

data class ShizukuStatus(
    val state: ShizukuConnectionState,
    val installed: Boolean,
    val running: Boolean,
    val binderConnected: Boolean,
    val permissionGranted: Boolean,
    val executionUid: Int,
    val identity: ExecutionIdentity,
    val serverVersion: Int,
    val suiActive: Boolean,
    val serviceReady: Boolean,
    val lastErrorCode: StateprintErrorCode? = null,
    val lastErrorMessage: String? = null,
)

data class RuntimeStatus(
    val schemaVersion: Int = 1,
    val appVersion: String,
    val versionCode: Int,
    val applicationId: String,
    val deviceProfile: DeviceProfile,
    val shizuku: ShizukuStatus,
)

data class Capability(
    val id: String,
    val name: String,
    val category: String,
    val available: Boolean,
    val readable: Boolean,
    val writable: Boolean,
    val restorable: Boolean,
    val executionIdentity: ExecutionIdentity,
    val minimumAndroidVersion: Int,
    val maximumAndroidVersion: Int?,
    val tested: Boolean,
    val reason: String,
    val riskLevel: RiskLevel,
    val requiredPermission: String,
)

data class CapabilityReport(
    val schemaVersion: Int = 1,
    val inspectedAt: Long,
    val executionUid: Int,
    val executionIdentity: ExecutionIdentity,
    val capabilities: List<Capability>,
)

data class SettingRecord(
    val id: String,
    val label: String,
    val namespace: SettingNamespace,
    val key: String,
    val valueType: SettingValueType,
    val normalizedValue: String?,
    val rawValue: String?,
    val unit: String,
    val captureStatus: CaptureStatus,
    val readable: Boolean,
    val writable: Boolean,
    val restorable: Boolean,
    val reason: String? = null,
)

data class PackageRecord(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val isSystemApp: Boolean,
    val enabled: Boolean,
    val installedForCurrentUser: Boolean,
    val protectedPackage: Boolean,
    val protectionReason: String? = null,
    val captureStatus: CaptureStatus,
    val grantedDangerousPermissions: List<String> = emptyList(),
)

data class PackageInventoryPage(
    val schemaVersion: Int = 1,
    val packages: List<PackageRecord>,
    val nextCursor: String?,
    val totalObserved: Int,
    val complete: Boolean,
    val warning: String? = null,
)

data class AppOpRecord(
    val packageName: String,
    val operationId: String,
    val mode: AppOpMode,
    val rawMode: String,
    val captureStatus: CaptureStatus,
    val observedAt: Long,
    val source: String,
    val compatibilityNote: String? = null,
)

data class CategoryCoverage(
    val category: SnapshotCategory,
    val captureStatus: CaptureStatus,
    val recordCount: Int,
    val categoryHash: String,
    val errorCode: StateprintErrorCode? = null,
    val message: String? = null,
)

data class SnapshotPayload(
    val schemaVersion: Int = 1,
    val settings: List<SettingRecord>,
    val packages: List<PackageRecord>,
    val appOps: List<AppOpRecord>,
)

data class Snapshot(
    val id: String,
    val name: String,
    val description: String,
    val createdAt: Long,
    val parentSnapshotId: String?,
    val parentStatus: ParentLineageStatus,
    val deviceProfile: DeviceProfile,
    val schemaVersion: Int,
    val applicationVersion: String,
    val complete: Boolean,
    val snapshotHash: String,
    val categoryCoverage: List<CategoryCoverage>,
    val tags: List<String>,
    val payload: SnapshotPayload?,
    val createdByRestoreSessionId: String? = null,
    val decryptionError: String? = null,
)

data class DiffEntry(
    val id: String,
    val category: SnapshotCategory,
    val recordIdentifier: String,
    val label: String,
    val changeType: DiffChangeType,
    val previousValue: String?,
    val currentValue: String?,
    val restorable: Boolean,
    val warning: String? = null,
    val reason: String? = null,
)

data class DiffSummary(
    val added: Int,
    val removed: Int,
    val modified: Int,
    val unchanged: Int,
    val unsupported: Int,
    val unknown: Int,
    val notCaptured: Int,
)

data class ComparisonReport(
    val schemaVersion: Int = 1,
    val snapshotAId: String,
    val snapshotBId: String,
    val snapshotAName: String,
    val snapshotBName: String,
    val identical: Boolean,
    val summary: DiffSummary,
    val entries: List<DiffEntry>,
)

data class RestorePlanEntry(
    val operationId: String,
    val settingId: String,
    val label: String,
    val namespace: SettingNamespace,
    val key: String,
    val currentValue: String?,
    val targetValue: String?,
    val eligible: Boolean,
    val selectedByDefault: Boolean,
    val conflictDetected: Boolean,
    val reason: String,
    val warning: String? = null,
)

data class RestorePlan(
    val schemaVersion: Int = 1,
    val planId: String,
    val confirmationToken: String,
    val targetSnapshotId: String,
    val targetSnapshotName: String,
    val compatibleDevice: Boolean,
    val compatibilityMessage: String,
    val safetySnapshotRequired: Boolean,
    val entries: List<RestorePlanEntry>,
)

data class RestoreOperation(
    val operationId: String,
    val settingKey: String,
    val label: String,
    val previousValue: String?,
    val targetValue: String?,
    val finalValue: String?,
    val privilegeUid: Int,
    val executionResult: RestoreOperationStatus,
    val verificationResult: String,
    val compensationResult: String,
    val errorCode: StateprintErrorCode? = null,
    val errorMessage: String? = null,
    val updatedAt: Long,
)

data class RestoreSession(
    val schemaVersion: Int = 1,
    val sessionId: String,
    val targetSnapshotId: String,
    val safetySnapshotId: String?,
    val status: RestoreSessionStatus,
    val startedAt: Long,
    val completedAt: Long?,
    val operations: List<RestoreOperation>,
    val summaryMessage: String,
)

data class ActivityRecord(
    val id: String,
    val timestamp: Long,
    val type: ActivityType,
    val title: String,
    val status: String,
    val relatedSnapshotId: String?,
    val relatedSessionId: String?,
    val details: String,
)
