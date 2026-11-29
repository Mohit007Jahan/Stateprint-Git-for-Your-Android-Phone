package dev.stateprint.android.domain.repository

import dev.stateprint.android.domain.model.ActivityRecord
import dev.stateprint.android.domain.model.AppOpRecord
import dev.stateprint.android.domain.model.CapabilityReport
import dev.stateprint.android.domain.model.PackageInventoryPage
import dev.stateprint.android.domain.model.RestoreSession
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.ShizukuStatus
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotPayload
import kotlinx.coroutines.flow.Flow

data class PrivilegedRuntimeInfo(
    val uid: Int,
    val pid: Int,
    val serverVersion: Int,
    val sdkLevel: Int,
    val selinuxEnforcing: Boolean?,
)

data class PrivilegedOperationOutcome(
    val success: Boolean,
    val operationId: String,
    val observedValue: String?,
    val errorCode: String? = null,
    val message: String,
)

/**
 * Abstraction over the privileged UserService layer.
 * Production uses Shizuku AIDL IPC; JVM/unit tests inject FakePrivilegedBackend.
 */
interface PrivilegedBackend {
  suspend fun getShizukuStatus(): ShizukuStatus

  suspend fun getRuntimeInfo(): PrivilegedRuntimeInfo

  suspend fun getCapabilities(): CapabilityReport

  suspend fun inspectSystemSettings(categoryId: String): List<SettingRecord>

  suspend fun readSettingValue(namespace: SettingNamespace, key: String): String?

  suspend fun inspectPackages(cursor: String?, pageSize: Int): PackageInventoryPage

  suspend fun inspectAppOps(packageName: String): List<AppOpRecord>

  suspend fun applyAllowedSetting(
      operationId: String,
      value: String,
      expectedCurrentValue: String?,
  ): PrivilegedOperationOutcome

  suspend fun verifyOperation(
      operationId: String,
      expectedValue: String,
  ): PrivilegedOperationOutcome
}

interface SnapshotRepository {
  suspend fun saveSnapshot(
      snapshot: Snapshot,
      payload: SnapshotPayload,
  ): Snapshot

  suspend fun getSnapshot(snapshotId: String): Snapshot?

  suspend fun listSnapshots(page: Int, pageSize: Int): Pair<List<Snapshot>, Int>

  suspend fun countIncompleteSnapshots(): Int

  suspend fun renameSnapshot(snapshotId: String, newName: String): Snapshot

  suspend fun addTag(snapshotId: String, tag: String): Snapshot

  suspend fun removeTag(snapshotId: String, tag: String): Snapshot

  suspend fun deleteSnapshot(snapshotId: String): Boolean

  suspend fun pruneSafetySnapshots(keepLatestCount: Int): Int = 0

  fun observeSnapshots(): Flow<List<Snapshot>>
}

interface HistoryRepository {
  suspend fun recordActivity(activity: ActivityRecord)

  suspend fun listActivities(limit: Int): List<ActivityRecord>
}

interface RestoreRepository {
  suspend fun saveSession(session: RestoreSession)

  suspend fun getSession(sessionId: String): RestoreSession?

  suspend fun getInterruptedSessions(): List<RestoreSession>

  suspend fun clearAll()
}
