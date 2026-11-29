package dev.stateprint.android.snapshot

import dev.stateprint.android.domain.model.ActivityRecord
import dev.stateprint.android.domain.model.ActivityType
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.ParentLineageStatus
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.repository.HistoryRepository
import dev.stateprint.android.domain.repository.PrivilegedBackend
import dev.stateprint.android.domain.repository.SnapshotRepository
import dev.stateprint.android.domain.validation.DomainValidators
import dev.stateprint.android.security.SensitiveDataFilter
import java.util.UUID

class SnapshotManager(
    private val backend: PrivilegedBackend,
    private val snapshotRepository: SnapshotRepository,
    private val historyRepository: HistoryRepository,
    private val appVersion: String,
    private val deviceProfileProvider: () -> DeviceProfile,
) {
  private val collector = SnapshotCollector(backend)

  suspend fun createSnapshot(
      name: String,
      description: String,
      categories: Set<SnapshotCategory>,
      selectedAppOpsPackages: List<String>,
      tags: List<String>,
      createdByRestoreSessionId: String? = null,
      onProgress: (SnapshotCategory, String, Int, Int, String) -> Unit = { _, _, _, _, _ -> },
  ): Snapshot {
    val validName = DomainValidators.validateSnapshotName(name)
    if (categories.isEmpty()) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "Select at least one category to capture.",
      )
    }
    val validTags = tags.map { DomainValidators.validateTag(it) }.distinct()
    val validPackages = selectedAppOpsPackages.map { DomainValidators.validatePackageName(it) }
    val profile = SensitiveDataFilter.validateDeviceProfile(deviceProfileProvider())

    val (latestList, _) = snapshotRepository.listSnapshots(0, 1)
    val parent = latestList.firstOrNull()

    val collected = collector.collect(categories, validPackages, onProgress)
    val now = System.currentTimeMillis()
    val snapshotId = "snap-${UUID.randomUUID()}"

    val snapshot =
        Snapshot(
            id = snapshotId,
            name = validName,
            description = description.trim().take(500),
            createdAt = now,
            parentSnapshotId = parent?.id,
            parentStatus =
                if (parent != null) ParentLineageStatus.LINKED else ParentLineageStatus.ROOT,
            deviceProfile = profile,
            schemaVersion = 1,
            applicationVersion = appVersion,
            complete = collected.complete,
            snapshotHash = "",
            categoryCoverage = collected.coverage,
            tags = validTags,
            payload = collected.payload,
            createdByRestoreSessionId = createdByRestoreSessionId,
        )

    val saved = snapshotRepository.saveSnapshot(snapshot, collected.payload)
    historyRepository.recordActivity(
        ActivityRecord(
            id = "act-${UUID.randomUUID()}",
            timestamp = now,
            type = ActivityType.SNAPSHOT_CREATED,
            title = "Created snapshot '${saved.name}'",
            status = if (saved.complete) "COMPLETE" else "INCOMPLETE",
            relatedSnapshotId = saved.id,
            relatedSessionId = createdByRestoreSessionId,
            details =
                saved.categoryCoverage.joinToString("; ") {
                  "${it.category.name}=${it.captureStatus.name}(${it.recordCount})"
                },
        )
    )
    return saved
  }

  suspend fun getSnapshot(snapshotId: String): Snapshot {
    val validId = DomainValidators.validateSnapshotId(snapshotId)
    return snapshotRepository.getSnapshot(validId)
        ?: throw StateprintException(
            StateprintErrorCode.DATABASE_ERROR,
            "Snapshot '$validId' was not found.",
        )
  }

  suspend fun listSnapshots(page: Int, pageSize: Int): Triple<List<Snapshot>, Int, Int> {
    val (items, total) = snapshotRepository.listSnapshots(page, pageSize)
    val incomplete = snapshotRepository.countIncompleteSnapshots()
    return Triple(items, total, incomplete)
  }

  suspend fun renameSnapshot(snapshotId: String, newName: String): Snapshot {
    val validId = DomainValidators.validateSnapshotId(snapshotId)
    val validName = DomainValidators.validateSnapshotName(newName)
    val renamed = snapshotRepository.renameSnapshot(validId, validName)
    historyRepository.recordActivity(
        ActivityRecord(
            id = "act-${UUID.randomUUID()}",
            timestamp = System.currentTimeMillis(),
            type = ActivityType.SNAPSHOT_RENAMED,
            title = "Renamed snapshot to '$validName'",
            status = "COMPLETED",
            relatedSnapshotId = validId,
            relatedSessionId = null,
            details = "Snapshot ID: $validId",
        )
    )
    return renamed
  }

  suspend fun addTag(snapshotId: String, tag: String): Snapshot {
    val validId = DomainValidators.validateSnapshotId(snapshotId)
    val validTag = DomainValidators.validateTag(tag)
    return snapshotRepository.addTag(validId, validTag)
  }

  suspend fun removeTag(snapshotId: String, tag: String): Snapshot {
    val validId = DomainValidators.validateSnapshotId(snapshotId)
    val validTag = DomainValidators.validateTag(tag)
    return snapshotRepository.removeTag(validId, validTag)
  }

  suspend fun deleteSnapshot(snapshotId: String): Boolean {
    val validId = DomainValidators.validateSnapshotId(snapshotId)
    val deleted = snapshotRepository.deleteSnapshot(validId)
    if (deleted) {
      historyRepository.recordActivity(
          ActivityRecord(
              id = "act-${UUID.randomUUID()}",
              timestamp = System.currentTimeMillis(),
              type = ActivityType.SNAPSHOT_DELETED,
              title = "Deleted snapshot $validId",
              status = "COMPLETED",
              relatedSnapshotId = null,
              relatedSessionId = null,
              details = "Child snapshots preserved with PARENT_UNAVAILABLE status",
          )
      )
    }
    return deleted
  }

  suspend fun pruneSafetySnapshots(keepLatestCount: Int = 3): Int {
    val pruned = snapshotRepository.pruneSafetySnapshots(keepLatestCount)
    if (pruned > 0) {
      historyRepository.recordActivity(
          ActivityRecord(
              id = "act-${UUID.randomUUID()}",
              timestamp = System.currentTimeMillis(),
              type = ActivityType.SNAPSHOT_DELETED,
              title = "Pruned $pruned old safety snapshot(s)",
              status = "COMPLETED",
              relatedSnapshotId = null,
              relatedSessionId = null,
              details = "Kept newest ${keepLatestCount.coerceAtLeast(1)} pre-restore safety snapshot(s); user snapshots preserved",
          )
      )
    }
    return pruned
  }
}
