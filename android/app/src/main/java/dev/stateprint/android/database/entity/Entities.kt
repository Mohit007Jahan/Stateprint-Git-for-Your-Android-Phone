package dev.stateprint.android.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "device_profiles",
    indices = [Index(value = ["compatibilitySignature"], unique = true)],
)
data class DeviceProfileEntity(
    @PrimaryKey val id: String,
    val manufacturer: String,
    val model: String,
    val deviceProduct: String,
    val androidRelease: String,
    val sdkLevel: Int,
    val compatibilitySignature: String,
)

@Entity(
    tableName = "snapshot_payloads",
)
data class SnapshotPayloadEntity(
    @PrimaryKey val id: String,
    val cipherAlgorithm: String,
    val ivBase64: String,
    val ciphertextBlob: ByteArray,
    val payloadSha256: String,
)

@Entity(
    tableName = "snapshots",
    foreignKeys = [
      ForeignKey(
          entity = DeviceProfileEntity::class,
          parentColumns = ["id"],
          childColumns = ["deviceProfileId"],
          onDelete = ForeignKey.RESTRICT,
      ),
      ForeignKey(
          entity = SnapshotPayloadEntity::class,
          parentColumns = ["id"],
          childColumns = ["payloadReference"],
          onDelete = ForeignKey.RESTRICT,
      ),
    ],
    indices = [
      Index(value = ["createdAt"]),
      Index(value = ["parentSnapshotId"]),
      Index(value = ["deviceProfileId"]),
      Index(value = ["payloadReference"], unique = true),
    ],
)
data class SnapshotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val createdAt: Long,
    val parentSnapshotId: String?,
    val parentStatus: String,
    val deviceProfileId: String,
    val schemaVersion: Int,
    val applicationVersion: String,
    val complete: Boolean,
    val snapshotHash: String,
    val payloadReference: String,
    val createdByRestoreSessionId: String?,
)

@Entity(
    tableName = "snapshot_categories",
    foreignKeys = [
      ForeignKey(
          entity = SnapshotEntity::class,
          parentColumns = ["id"],
          childColumns = ["snapshotId"],
          onDelete = ForeignKey.CASCADE,
      ),
    ],
    indices = [Index(value = ["snapshotId"])],
)
data class SnapshotCategoryEntity(
    @PrimaryKey val id: String,
    val snapshotId: String,
    val category: String,
    val captureStatus: String,
    val recordCount: Int,
    val categoryHash: String,
    val errorCode: String?,
    val message: String?,
)

@Entity(
    tableName = "snapshot_tags",
    foreignKeys = [
      ForeignKey(
          entity = SnapshotEntity::class,
          parentColumns = ["id"],
          childColumns = ["snapshotId"],
          onDelete = ForeignKey.CASCADE,
      ),
    ],
    indices = [Index(value = ["snapshotId", "tag"], unique = true)],
)
data class SnapshotTagEntity(
    @PrimaryKey val id: String,
    val snapshotId: String,
    val tag: String,
    val createdAt: Long,
)

@Entity(
    tableName = "restore_sessions",
    indices = [Index(value = ["startedAt"]), Index(value = ["status"])],
)
data class RestoreSessionEntity(
    @PrimaryKey val id: String,
    val targetSnapshotId: String,
    val safetySnapshotId: String?,
    val status: String,
    val startedAt: Long,
    val completedAt: Long?,
    val summaryMessage: String,
)

@Entity(
    tableName = "restore_operations",
    foreignKeys = [
      ForeignKey(
          entity = RestoreSessionEntity::class,
          parentColumns = ["id"],
          childColumns = ["sessionId"],
          onDelete = ForeignKey.CASCADE,
      ),
    ],
    indices = [Index(value = ["sessionId"]), Index(value = ["operationId"], unique = true)],
)
data class RestoreOperationEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val operationId: String,
    val settingKey: String,
    val label: String,
    val previousValue: String?,
    val targetValue: String?,
    val finalValue: String?,
    val privilegeUid: Int,
    val executionResult: String,
    val verificationResult: String,
    val compensationResult: String,
    val errorCode: String?,
    val errorMessage: String?,
    val updatedAt: Long,
)

@Entity(
    tableName = "activities",
    indices = [Index(value = ["timestamp"])],
)
data class ActivityEntity(
    @PrimaryKey val id: String,
    val timestamp: Long,
    val type: String,
    val title: String,
    val status: String,
    val relatedSnapshotId: String?,
    val relatedSessionId: String?,
    val details: String,
)
