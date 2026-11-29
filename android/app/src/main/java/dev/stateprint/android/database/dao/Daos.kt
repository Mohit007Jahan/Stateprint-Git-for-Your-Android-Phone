package dev.stateprint.android.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import dev.stateprint.android.database.entity.ActivityEntity
import dev.stateprint.android.database.entity.DeviceProfileEntity
import dev.stateprint.android.database.entity.RestoreOperationEntity
import dev.stateprint.android.database.entity.RestoreSessionEntity
import dev.stateprint.android.database.entity.SnapshotCategoryEntity
import dev.stateprint.android.database.entity.SnapshotEntity
import dev.stateprint.android.database.entity.SnapshotPayloadEntity
import dev.stateprint.android.database.entity.SnapshotTagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceProfileDao {
  @Query("SELECT * FROM device_profiles WHERE compatibilitySignature = :signature LIMIT 1")
  suspend fun findBySignature(signature: String): DeviceProfileEntity?

  @Query("SELECT * FROM device_profiles WHERE id = :id LIMIT 1")
  suspend fun findById(id: String): DeviceProfileEntity?

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertIfAbsent(profile: DeviceProfileEntity): Long

  @Query("DELETE FROM device_profiles")
  suspend fun deleteAll()
}

@Dao
interface SnapshotDao {
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPayload(payload: SnapshotPayloadEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertSnapshot(snapshot: SnapshotEntity)

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertCategories(categories: List<SnapshotCategoryEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertTags(tags: List<SnapshotTagEntity>)

  @Query("SELECT * FROM snapshots WHERE id = :id LIMIT 1")
  suspend fun getSnapshotById(id: String): SnapshotEntity?

  @Query("SELECT * FROM snapshots ORDER BY createdAt DESC LIMIT :limit OFFSET :offset")
  suspend fun listSnapshots(limit: Int, offset: Int): List<SnapshotEntity>

  @Query("SELECT * FROM snapshots ORDER BY createdAt DESC")
  fun observeAllSnapshots(): Flow<List<SnapshotEntity>>

  @Query("SELECT COUNT(*) FROM snapshots")
  suspend fun countSnapshots(): Int

  @Query("SELECT COUNT(*) FROM snapshots WHERE complete = 0")
  suspend fun countIncompleteSnapshots(): Int

  @Query("SELECT * FROM snapshot_categories WHERE snapshotId = :snapshotId")
  suspend fun getCategoriesForSnapshot(snapshotId: String): List<SnapshotCategoryEntity>

  @Query("SELECT * FROM snapshot_tags WHERE snapshotId = :snapshotId ORDER BY createdAt ASC")
  suspend fun getTagsForSnapshot(snapshotId: String): List<SnapshotTagEntity>

  @Query("SELECT * FROM snapshot_payloads WHERE id = :payloadId LIMIT 1")
  suspend fun getPayloadById(payloadId: String): SnapshotPayloadEntity?

  @Query("UPDATE snapshots SET name = :newName WHERE id = :snapshotId")
  suspend fun renameSnapshot(snapshotId: String, newName: String): Int

  @Query("DELETE FROM snapshot_tags WHERE snapshotId = :snapshotId AND tag = :tag")
  suspend fun deleteTag(snapshotId: String, tag: String): Int

  @Query(
      "UPDATE snapshots SET parentSnapshotId = NULL, parentStatus = 'PARENT_UNAVAILABLE' WHERE parentSnapshotId = :deletedParentId"
  )
  suspend fun detachChildrenOnParentDelete(deletedParentId: String)

  @Query("DELETE FROM snapshots WHERE id = :snapshotId")
  suspend fun deleteSnapshotRow(snapshotId: String): Int

  @Query("DELETE FROM snapshot_payloads WHERE id = :payloadId")
  suspend fun deletePayloadById(payloadId: String): Int

  @Transaction
  suspend fun insertCompleteSnapshot(
      snapshot: SnapshotEntity,
      payload: SnapshotPayloadEntity,
      categories: List<SnapshotCategoryEntity>,
      tags: List<SnapshotTagEntity>,
  ) {
    insertPayload(payload)
    insertSnapshot(snapshot)
    if (categories.isNotEmpty()) insertCategories(categories)
    if (tags.isNotEmpty()) insertTags(tags)
  }

  @Transaction
  suspend fun deleteSnapshotPreservingChildren(snapshotId: String): Boolean {
    val existing = getSnapshotById(snapshotId) ?: return false
    detachChildrenOnParentDelete(snapshotId)
    val deleted = deleteSnapshotRow(snapshotId)
    deletePayloadById(existing.payloadReference)
    return deleted > 0
  }

  @Query(
      "SELECT id FROM snapshots WHERE createdByRestoreSessionId IS NOT NULL ORDER BY createdAt DESC"
  )
  suspend fun listSafetySnapshotIdsNewestFirst(): List<String>

  @Query("DELETE FROM snapshots")
  suspend fun deleteAllSnapshots()

  @Query("DELETE FROM snapshot_payloads")
  suspend fun deleteAllPayloads()
}

@Dao
interface RestoreDao {
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSession(session: RestoreSessionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertOperations(operations: List<RestoreOperationEntity>)

  @Query("SELECT * FROM restore_sessions WHERE id = :sessionId LIMIT 1")
  suspend fun getSession(sessionId: String): RestoreSessionEntity?

  @Query("SELECT * FROM restore_operations WHERE sessionId = :sessionId ORDER BY updatedAt ASC")
  suspend fun getOperations(sessionId: String): List<RestoreOperationEntity>

  @Query(
      "SELECT * FROM restore_sessions WHERE status IN ('PREPARING', 'VALIDATING', 'SAFETY_SNAPSHOT_CREATED', 'EXECUTING', 'VERIFYING', 'RECOVERY_REQUIRED', 'COMPENSATING') ORDER BY startedAt DESC"
  )
  suspend fun getInterruptedSessions(): List<RestoreSessionEntity>

  @Query("SELECT * FROM restore_operations WHERE operationId = :operationId LIMIT 1")
  suspend fun getOperationByOperationId(operationId: String): RestoreOperationEntity?

  @Transaction
  suspend fun saveSessionWithOperations(
      session: RestoreSessionEntity,
      operations: List<RestoreOperationEntity>,
  ) {
    upsertSession(session)
    if (operations.isNotEmpty()) upsertOperations(operations)
  }

  @Query("DELETE FROM restore_sessions")
  suspend fun deleteAllSessions()
}

@Dao
interface ActivityDao {
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertActivity(activity: ActivityEntity)

  @Query("SELECT * FROM activities ORDER BY timestamp DESC LIMIT :limit")
  suspend fun listActivities(limit: Int): List<ActivityEntity>

  @Query("DELETE FROM activities")
  suspend fun deleteAll()
}
