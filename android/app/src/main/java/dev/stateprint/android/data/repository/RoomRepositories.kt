package dev.stateprint.android.data.repository

import dev.stateprint.android.database.StateprintDatabase
import dev.stateprint.android.database.entity.ActivityEntity
import dev.stateprint.android.database.entity.DeviceProfileEntity
import dev.stateprint.android.database.entity.RestoreOperationEntity
import dev.stateprint.android.database.entity.RestoreSessionEntity
import dev.stateprint.android.database.entity.SnapshotCategoryEntity
import dev.stateprint.android.database.entity.SnapshotEntity
import dev.stateprint.android.database.entity.SnapshotPayloadEntity
import dev.stateprint.android.database.entity.SnapshotTagEntity
import dev.stateprint.android.domain.model.ActivityRecord
import dev.stateprint.android.domain.model.ActivityType
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.CategoryCoverage
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.ParentLineageStatus
import dev.stateprint.android.domain.model.RestoreOperation
import dev.stateprint.android.domain.model.RestoreOperationStatus
import dev.stateprint.android.domain.model.RestoreSession
import dev.stateprint.android.domain.model.RestoreSessionStatus
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.SnapshotPayload
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.repository.HistoryRepository
import dev.stateprint.android.domain.repository.RestoreRepository
import dev.stateprint.android.domain.repository.SnapshotRepository
import dev.stateprint.android.security.EncryptedPayload
import dev.stateprint.android.security.SnapshotCipher
import dev.stateprint.android.snapshot.SnapshotHasher
import dev.stateprint.android.snapshot.SnapshotSerializer
import dev.stateprint.android.snapshot.SnapshotValidator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.util.UUID

class RoomSnapshotRepository(
    private val db: StateprintDatabase,
    private val cipher: SnapshotCipher,
) : SnapshotRepository {

  private val snapshotDao = db.snapshotDao()
  private val profileDao = db.deviceProfileDao()

  override suspend fun saveSnapshot(
      snapshot: Snapshot,
      payload: SnapshotPayload,
  ): Snapshot {
    val existingProfile = profileDao.findBySignature(snapshot.deviceProfile.compatibilitySignature)
    val profileId =
        existingProfile?.id
            ?: UUID.randomUUID().toString().also { newId ->
              profileDao.insertIfAbsent(
                  DeviceProfileEntity(
                      id = newId,
                      manufacturer = snapshot.deviceProfile.manufacturer,
                      model = snapshot.deviceProfile.model,
                      deviceProduct = snapshot.deviceProfile.deviceProduct,
                      androidRelease = snapshot.deviceProfile.androidRelease,
                      sdkLevel = snapshot.deviceProfile.sdkLevel,
                      compatibilitySignature = snapshot.deviceProfile.compatibilitySignature,
                  )
              )
            }

    val canonicalJson = SnapshotSerializer.serializePayload(payload)
    val payloadSha = SnapshotHasher.sha256Hex(canonicalJson)
    val encrypted = cipher.encrypt(canonicalJson.toByteArray(StandardCharsets.UTF_8))
    val payloadId = "pl-${UUID.randomUUID()}"

    val payloadEntity =
        SnapshotPayloadEntity(
            id = payloadId,
            cipherAlgorithm = encrypted.cipherAlgorithm,
            ivBase64 = encrypted.ivBase64,
            ciphertextBlob = encrypted.ciphertextBlob,
            payloadSha256 = payloadSha,
        )

    val snapshotEntity =
        SnapshotEntity(
            id = snapshot.id,
            name = snapshot.name,
            description = snapshot.description,
            createdAt = snapshot.createdAt,
            parentSnapshotId = snapshot.parentSnapshotId,
            parentStatus = snapshot.parentStatus.name,
            deviceProfileId = profileId,
            schemaVersion = snapshot.schemaVersion,
            applicationVersion = snapshot.applicationVersion,
            complete = snapshot.complete,
            snapshotHash = payloadSha,
            payloadReference = payloadId,
            createdByRestoreSessionId = snapshot.createdByRestoreSessionId,
        )

    val categoryEntities =
        snapshot.categoryCoverage.map { cov ->
          SnapshotCategoryEntity(
              id = "cat-${UUID.randomUUID()}",
              snapshotId = snapshot.id,
              category = cov.category.name,
              captureStatus = cov.captureStatus.name,
              recordCount = cov.recordCount,
              categoryHash = cov.categoryHash,
              errorCode = cov.errorCode?.name,
              message = cov.message,
          )
        }

    val tagEntities =
        snapshot.tags.distinct().map { tag ->
          SnapshotTagEntity(
              id = "tag-${UUID.randomUUID()}",
              snapshotId = snapshot.id,
              tag = tag,
              createdAt = snapshot.createdAt,
          )
        }

    snapshotDao.insertCompleteSnapshot(
        snapshot = snapshotEntity,
        payload = payloadEntity,
        categories = categoryEntities,
        tags = tagEntities,
    )

    return snapshot.copy(snapshotHash = payloadSha, payload = payload)
  }

  override suspend fun getSnapshot(snapshotId: String): Snapshot? {
    val entity = snapshotDao.getSnapshotById(snapshotId) ?: return null
    return hydrateSnapshot(entity, includePayload = true)
  }

  override suspend fun listSnapshots(page: Int, pageSize: Int): Pair<List<Snapshot>, Int> {
    val safeSize = pageSize.coerceIn(1, 100)
    val offset = page.coerceAtLeast(0) * safeSize
    val rows = snapshotDao.listSnapshots(safeSize, offset)
    val total = snapshotDao.countSnapshots()
    val hydrated = rows.map { hydrateSnapshot(it, includePayload = false) }
    return hydrated to total
  }

  override suspend fun countIncompleteSnapshots(): Int = snapshotDao.countIncompleteSnapshots()

  override suspend fun renameSnapshot(snapshotId: String, newName: String): Snapshot {
    val updated = snapshotDao.renameSnapshot(snapshotId, newName)
    if (updated == 0) {
      throw StateprintException(StateprintErrorCode.DATABASE_ERROR, "Snapshot not found.")
    }
    return getSnapshot(snapshotId)!!
  }

  override suspend fun addTag(snapshotId: String, tag: String): Snapshot {
    snapshotDao.getSnapshotById(snapshotId)
        ?: throw StateprintException(StateprintErrorCode.DATABASE_ERROR, "Snapshot not found.")
    snapshotDao.insertTags(
        listOf(
            SnapshotTagEntity(
                id = "tag-${UUID.randomUUID()}",
                snapshotId = snapshotId,
                tag = tag,
                createdAt = System.currentTimeMillis(),
            )
        )
    )
    return getSnapshot(snapshotId)!!
  }

  override suspend fun removeTag(snapshotId: String, tag: String): Snapshot {
    snapshotDao.deleteTag(snapshotId, tag)
    return getSnapshot(snapshotId)
        ?: throw StateprintException(StateprintErrorCode.DATABASE_ERROR, "Snapshot not found.")
  }

  override suspend fun deleteSnapshot(snapshotId: String): Boolean =
      snapshotDao.deleteSnapshotPreservingChildren(snapshotId)

  override suspend fun pruneSafetySnapshots(keepLatestCount: Int): Int {
    val keep = keepLatestCount.coerceAtLeast(1)
    val safetyIds = snapshotDao.listSafetySnapshotIdsNewestFirst()
    val toDelete = safetyIds.drop(keep)
    var pruned = 0
    for (id in toDelete) {
      if (snapshotDao.deleteSnapshotPreservingChildren(id)) {
        pruned++
      }
    }
    return pruned
  }

  override fun observeSnapshots(): Flow<List<Snapshot>> =
      snapshotDao.observeAllSnapshots().map { list ->
        list.map { hydrateSnapshot(it, includePayload = false) }
      }

  private suspend fun hydrateSnapshot(
      entity: SnapshotEntity,
      includePayload: Boolean,
  ): Snapshot {
    val profileEntity = profileDao.findById(entity.deviceProfileId)
    val profile =
        profileEntity?.let {
          DeviceProfile(
              manufacturer = it.manufacturer,
              model = it.model,
              deviceProduct = it.deviceProduct,
              androidRelease = it.androidRelease,
              sdkLevel = it.sdkLevel,
              compatibilitySignature = it.compatibilitySignature,
          )
        }
            ?: DeviceProfile(
                manufacturer = "Unknown",
                model = "Unknown",
                deviceProduct = "Unknown",
                androidRelease = "Unknown",
                sdkLevel = 0,
                compatibilitySignature = "unknown",
            )

    val categories =
        snapshotDao.getCategoriesForSnapshot(entity.id).map { cat ->
          CategoryCoverage(
              category = SnapshotCategory.valueOf(cat.category),
              captureStatus = CaptureStatus.valueOf(cat.captureStatus),
              recordCount = cat.recordCount,
              categoryHash = cat.categoryHash,
              errorCode = cat.errorCode?.let { StateprintErrorCode.valueOf(it) },
              message = cat.message,
          )
        }
    val tags = snapshotDao.getTagsForSnapshot(entity.id).map { it.tag }

    var payload: SnapshotPayload? = null
    var decryptionError: String? = null

    if (includePayload) {
      val payloadEntity = snapshotDao.getPayloadById(entity.payloadReference)
      if (payloadEntity == null) {
        decryptionError = "Encrypted snapshot payload row is missing."
      } else {
        try {
          val plainBytes =
              cipher.decrypt(
                  EncryptedPayload(
                      cipherAlgorithm = payloadEntity.cipherAlgorithm,
                      ivBase64 = payloadEntity.ivBase64,
                      ciphertextBlob = payloadEntity.ciphertextBlob,
                  )
              )
          val plainJson = String(plainBytes, StandardCharsets.UTF_8)
          if (!SnapshotValidator.verifyPayloadIntegrity(plainJson, payloadEntity.payloadSha256)) {
            decryptionError = "Snapshot integrity hash verification failed."
          } else {
            val parsed = SnapshotSerializer.deserializePayload(plainJson)
            SnapshotValidator.validateParsedPayload(parsed)
            payload = parsed
          }
        } catch (t: Throwable) {
          decryptionError = t.message ?: "Unable to decrypt snapshot payload."
        }
      }
    }

    return Snapshot(
        id = entity.id,
        name = entity.name,
        description = entity.description,
        createdAt = entity.createdAt,
        parentSnapshotId = entity.parentSnapshotId,
        parentStatus = ParentLineageStatus.valueOf(entity.parentStatus),
        deviceProfile = profile,
        schemaVersion = entity.schemaVersion,
        applicationVersion = entity.applicationVersion,
        complete = entity.complete,
        snapshotHash = entity.snapshotHash,
        categoryCoverage = categories,
        tags = tags,
        payload = payload,
        createdByRestoreSessionId = entity.createdByRestoreSessionId,
        decryptionError = decryptionError,
    )
  }
}

class RoomHistoryRepository(private val db: StateprintDatabase) : HistoryRepository {
  private val dao = db.activityDao()

  override suspend fun recordActivity(activity: ActivityRecord) {
    dao.insertActivity(
        ActivityEntity(
            id = activity.id,
            timestamp = activity.timestamp,
            type = activity.type.name,
            title = activity.title,
            status = activity.status,
            relatedSnapshotId = activity.relatedSnapshotId,
            relatedSessionId = activity.relatedSessionId,
            details = activity.details,
        )
    )
  }

  override suspend fun listActivities(limit: Int): List<ActivityRecord> {
    return dao.listActivities(limit.coerceIn(1, 500)).map { row ->
      ActivityRecord(
          id = row.id,
          timestamp = row.timestamp,
          type = ActivityType.valueOf(row.type),
          title = row.title,
          status = row.status,
          relatedSnapshotId = row.relatedSnapshotId,
          relatedSessionId = row.relatedSessionId,
          details = row.details,
      )
    }
  }
}

class RoomRestoreRepository(private val db: StateprintDatabase) : RestoreRepository {
  private val dao = db.restoreDao()

  override suspend fun saveSession(session: RestoreSession) {
    val sessionEntity =
        RestoreSessionEntity(
            id = session.sessionId,
            targetSnapshotId = session.targetSnapshotId,
            safetySnapshotId = session.safetySnapshotId,
            status = session.status.name,
            startedAt = session.startedAt,
            completedAt = session.completedAt,
            summaryMessage = session.summaryMessage,
        )
    val opEntities =
        session.operations.map { op ->
          RestoreOperationEntity(
              id = "rop-${op.operationId}",
              sessionId = session.sessionId,
              operationId = op.operationId,
              settingKey = op.settingKey,
              label = op.label,
              previousValue = op.previousValue,
              targetValue = op.targetValue,
              finalValue = op.finalValue,
              privilegeUid = op.privilegeUid,
              executionResult = op.executionResult.name,
              verificationResult = op.verificationResult,
              compensationResult = op.compensationResult,
              errorCode = op.errorCode?.name,
              errorMessage = op.errorMessage,
              updatedAt = op.updatedAt,
          )
        }
    dao.saveSessionWithOperations(sessionEntity, opEntities)
  }

  override suspend fun getSession(sessionId: String): RestoreSession? {
    val session = dao.getSession(sessionId) ?: return null
    val ops = dao.getOperations(sessionId).map { toDomainOp(it) }
    return toDomainSession(session, ops)
  }

  override suspend fun getInterruptedSessions(): List<RestoreSession> {
    return dao.getInterruptedSessions().map { session ->
      val ops = dao.getOperations(session.id).map { toDomainOp(it) }
      toDomainSession(session, ops)
    }
  }

  override suspend fun clearAll() {
    dao.deleteAllSessions()
  }

  private fun toDomainOp(op: RestoreOperationEntity): RestoreOperation =
      RestoreOperation(
          operationId = op.operationId,
          settingKey = op.settingKey,
          label = op.label,
          previousValue = op.previousValue,
          targetValue = op.targetValue,
          finalValue = op.finalValue,
          privilegeUid = op.privilegeUid,
          executionResult = RestoreOperationStatus.valueOf(op.executionResult),
          verificationResult = op.verificationResult,
          compensationResult = op.compensationResult,
          errorCode = op.errorCode?.let { StateprintErrorCode.valueOf(it) },
          errorMessage = op.errorMessage,
          updatedAt = op.updatedAt,
      )

  private fun toDomainSession(
      session: RestoreSessionEntity,
      ops: List<RestoreOperation>,
  ): RestoreSession =
      RestoreSession(
          sessionId = session.id,
          targetSnapshotId = session.targetSnapshotId,
          safetySnapshotId = session.safetySnapshotId,
          status = RestoreSessionStatus.valueOf(session.status),
          startedAt = session.startedAt,
          completedAt = session.completedAt,
          operations = ops,
          summaryMessage = session.summaryMessage,
      )
}
