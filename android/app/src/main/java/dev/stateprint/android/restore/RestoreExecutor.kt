package dev.stateprint.android.restore

import dev.stateprint.android.domain.model.ActivityRecord
import dev.stateprint.android.domain.model.ActivityType
import dev.stateprint.android.domain.model.RestoreOperation
import dev.stateprint.android.domain.model.RestoreOperationStatus
import dev.stateprint.android.domain.model.RestorePlan
import dev.stateprint.android.domain.model.RestoreSession
import dev.stateprint.android.domain.model.RestoreSessionStatus
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy
import dev.stateprint.android.domain.repository.HistoryRepository
import dev.stateprint.android.domain.repository.PrivilegedBackend
import dev.stateprint.android.domain.repository.RestoreRepository
import dev.stateprint.android.snapshot.SnapshotManager
import java.util.UUID

class RestoreExecutor(
    private val backend: PrivilegedBackend,
    private val snapshotManager: SnapshotManager,
    private val restoreRepository: RestoreRepository,
    private val historyRepository: HistoryRepository,
) {
  private val verifier = RestoreVerifier(backend)
  private val compensationManager = CompensationManager(backend, verifier)

  suspend fun execute(
      plan: RestorePlan,
      selectedSettingIds: Set<String> = emptySet(),
      onOperationCompleted: (RestoreOperation) -> Unit = {},
      onProgress: (String, String, String, RestoreSessionStatus, Int, Int, String) -> Unit =
          { _, _, _, _, _, _, _ -> },
  ): RestoreSession {
    val sessionId = "rst-${UUID.randomUUID()}"
    val startedAt = System.currentTimeMillis()
    val selectedEntries =
        plan.entries.filter { entry ->
          entry.eligible &&
              (selectedSettingIds.isEmpty() && entry.selectedByDefault ||
                  entry.settingId in selectedSettingIds ||
                  entry.operationId in selectedSettingIds)
        }

    if (selectedEntries.isEmpty()) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "No eligible settings selected for restoration.",
      )
    }

    var session =
        RestoreSession(
            sessionId = sessionId,
            targetSnapshotId = plan.targetSnapshotId,
            safetySnapshotId = null,
            status = RestoreSessionStatus.PREPARING,
            startedAt = startedAt,
            completedAt = null,
            operations = emptyList(),
            summaryMessage = "Preparing safe restore session",
        )
    restoreRepository.saveSession(session)

    // 1. Mandatory verified Pre-Restore Safety Snapshot
    val safetySnapshot =
        try {
          snapshotManager.createSnapshot(
              name = "Pre-restore safety (${plan.targetSnapshotName})",
              description = "Automatic safety checkpoint prior to restore session $sessionId",
              categories = setOf(SnapshotCategory.SYSTEM_SETTINGS),
              selectedAppOpsPackages = emptyList(),
              tags = listOf("pre-restore", "safety"),
              createdByRestoreSessionId = sessionId,
          )
        } catch (t: Throwable) {
          val failedSession =
              session.copy(
                  status = RestoreSessionStatus.FAILED,
                  completedAt = System.currentTimeMillis(),
                  summaryMessage =
                      "Aborted prior to device changes: safety snapshot failed (${t.message})",
              )
          restoreRepository.saveSession(failedSession)
          throw StateprintException(
              StateprintErrorCode.OPERATION_FAILED,
              failedSession.summaryMessage,
              t,
          )
        }

    if (!safetySnapshot.complete) {
      val failedSession =
          session.copy(
              safetySnapshotId = safetySnapshot.id,
              status = RestoreSessionStatus.FAILED,
              completedAt = System.currentTimeMillis(),
              summaryMessage =
                  "Aborted prior to device changes: safety snapshot coverage was incomplete.",
          )
      restoreRepository.saveSession(failedSession)
      throw StateprintException(
          StateprintErrorCode.OPERATION_FAILED,
          failedSession.summaryMessage,
      )
    }

    session =
        session.copy(
            safetySnapshotId = safetySnapshot.id,
            status = RestoreSessionStatus.SAFETY_SNAPSHOT_CREATED,
            summaryMessage = "Verified pre-restore safety snapshot ${safetySnapshot.id}",
        )
    restoreRepository.saveSession(session)

    val executedOps = mutableListOf<RestoreOperation>()
    var failureEncountered = false
    var interruptedByDisconnect = false
    var failureReason = ""

    val uid =
        try {
          backend.getRuntimeInfo().uid
        } catch (_: Throwable) {
          backend.getShizukuStatus().executionUid
        }

    for ((idx, entry) in selectedEntries.withIndex()) {
      // Idempotency guard: never re-execute an already verified operationId
      val existing = restoreRepository.getSession(sessionId)?.operations?.firstOrNull {
        it.operationId == entry.operationId && it.executionResult == RestoreOperationStatus.VERIFIED
      }
      if (existing != null) {
        executedOps.add(existing)
        continue
      }

      onProgress(
          sessionId,
          entry.operationId,
          entry.settingId,
          RestoreSessionStatus.EXECUTING,
          idx,
          selectedEntries.size,
          "Applying ${entry.label}",
      )

      val spec = RestoreAllowlistPolicy.findById(entry.settingId)
      if (spec == null || !spec.restoreEnabledInMvp || entry.targetValue == null) {
        executedOps.add(
            RestoreOperation(
                operationId = entry.operationId,
                settingKey = entry.settingId,
                label = entry.label,
                previousValue = entry.currentValue,
                targetValue = entry.targetValue,
                finalValue = entry.currentValue,
                privilegeUid = uid,
                executionResult = RestoreOperationStatus.SKIPPED,
                verificationResult = "Skipped",
                compensationResult = "None",
                updatedAt = System.currentTimeMillis(),
            )
        )
        continue
      }

      // Read current right before writing (optimistic concurrency)
      val liveCurrent =
          try {
            backend.readSettingValue(spec.namespace, spec.key)
          } catch (t: Throwable) {
            interruptedByDisconnect = true
            failureEncountered = true
            failureReason = "Lost privileged connection reading ${entry.label}: ${t.message}"
            executedOps.add(
                RestoreOperation(
                    operationId = entry.operationId,
                    settingKey = entry.settingId,
                    label = entry.label,
                    previousValue = entry.currentValue,
                    targetValue = entry.targetValue,
                    finalValue = null,
                    privilegeUid = uid,
                    executionResult = RestoreOperationStatus.FAILED,
                    verificationResult = "Not run",
                    compensationResult = "Pending",
                    errorCode = StateprintErrorCode.RESTORE_INTERRUPTED,
                    errorMessage = failureReason,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            break
          }

      if (liveCurrent != entry.currentValue) {
        failureEncountered = true
        failureReason =
            "Concurrent modification on ${entry.label}: planned '${entry.currentValue}', live '$liveCurrent'"
        executedOps.add(
            RestoreOperation(
                operationId = entry.operationId,
                settingKey = entry.settingId,
                label = entry.label,
                previousValue = liveCurrent,
                targetValue = entry.targetValue,
                finalValue = liveCurrent,
                privilegeUid = uid,
                executionResult = RestoreOperationStatus.CONFLICT_DETECTED,
                verificationResult = "Aborted prior to write",
                compensationResult = "Pending",
                errorCode = StateprintErrorCode.CONCURRENT_MODIFICATION,
                errorMessage = failureReason,
                updatedAt = System.currentTimeMillis(),
            )
        )
        break
      }

      val applyOutcome =
          try {
            backend.applyAllowedSetting(entry.settingId, entry.targetValue, entry.currentValue)
          } catch (t: Throwable) {
            interruptedByDisconnect = true
            failureEncountered = true
            failureReason = "Disconnected while writing ${entry.label}: ${t.message}"
            executedOps.add(
                RestoreOperation(
                    operationId = entry.operationId,
                    settingKey = entry.settingId,
                    label = entry.label,
                    previousValue = entry.currentValue,
                    targetValue = entry.targetValue,
                    finalValue = null,
                    privilegeUid = uid,
                    executionResult = RestoreOperationStatus.FAILED,
                    verificationResult = "Interrupted",
                    compensationResult = "Pending",
                    errorCode = StateprintErrorCode.RESTORE_INTERRUPTED,
                    errorMessage = failureReason,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            break
          }

      if (!applyOutcome.success) {
        failureEncountered = true
        failureReason = applyOutcome.message
        val errCode =
            applyOutcome.errorCode?.let {
              runCatching { StateprintErrorCode.valueOf(it) }.getOrNull()
            } ?: StateprintErrorCode.OPERATION_FAILED
        executedOps.add(
            RestoreOperation(
                operationId = entry.operationId,
                settingKey = entry.settingId,
                label = entry.label,
                previousValue = entry.currentValue,
                targetValue = entry.targetValue,
                finalValue = applyOutcome.observedValue,
                privilegeUid = uid,
                executionResult =
                    if (errCode == StateprintErrorCode.CONCURRENT_MODIFICATION)
                        RestoreOperationStatus.CONFLICT_DETECTED
                    else RestoreOperationStatus.FAILED,
                verificationResult = "Write failed",
                compensationResult = "Pending",
                errorCode = errCode,
                errorMessage = applyOutcome.message,
                updatedAt = System.currentTimeMillis(),
            )
        )
        break
      }

      // Read-back verification
      val verifyOutcome = verifier.verify(entry.settingId, entry.targetValue)
      if (!verifyOutcome.success) {
        failureEncountered = true
        failureReason = verifyOutcome.message
        executedOps.add(
            RestoreOperation(
                operationId = entry.operationId,
                settingKey = entry.settingId,
                label = entry.label,
                previousValue = entry.currentValue,
                targetValue = entry.targetValue,
                finalValue = verifyOutcome.observedValue,
                privilegeUid = uid,
                executionResult = RestoreOperationStatus.FAILED,
                verificationResult = verifyOutcome.message,
                compensationResult = "Pending",
                errorCode = StateprintErrorCode.VERIFICATION_FAILED,
                errorMessage = verifyOutcome.message,
                updatedAt = System.currentTimeMillis(),
            )
        )
        break
      }

      val op =
          RestoreOperation(
              operationId = entry.operationId,
              settingKey = entry.settingId,
              label = entry.label,
              previousValue = entry.currentValue,
              targetValue = entry.targetValue,
              finalValue = verifyOutcome.observedValue,
              privilegeUid = uid,
              executionResult = RestoreOperationStatus.VERIFIED,
              verificationResult = verifyOutcome.message,
              compensationResult = "Not needed",
              updatedAt = System.currentTimeMillis(),
          )
      executedOps.add(op)
      onOperationCompleted(op)

      session =
          session.copy(
              status = RestoreSessionStatus.EXECUTING,
              operations = executedOps.toList(),
          )
      restoreRepository.saveSession(session)

      onProgress(
          sessionId,
          entry.operationId,
          entry.settingId,
          RestoreSessionStatus.VERIFYING,
          idx + 1,
          selectedEntries.size,
          "Verified ${entry.label} = ${verifyOutcome.observedValue}",
      )
    }

    val finalSession =
        if (!failureEncountered) {
          session.copy(
              status = RestoreSessionStatus.COMPLETED,
              completedAt = System.currentTimeMillis(),
              operations = executedOps,
              summaryMessage = "Restored and verified ${executedOps.size} setting(s).",
          )
        } else {
          val hadVerifiedOps =
              executedOps.any { it.executionResult == RestoreOperationStatus.VERIFIED }
          if (!hadVerifiedOps) {
            session.copy(
                status =
                    if (interruptedByDisconnect) RestoreSessionStatus.RECOVERY_REQUIRED
                    else RestoreSessionStatus.FAILED,
                completedAt = System.currentTimeMillis(),
                operations = executedOps,
                summaryMessage = "Restore halted: $failureReason",
            )
          } else if (interruptedByDisconnect) {
            session.copy(
                status = RestoreSessionStatus.RECOVERY_REQUIRED,
                completedAt = null,
                operations = executedOps,
                summaryMessage =
                    "Restore interrupted after partial writes ($failureReason). Manual recovery check required.",
            )
          } else {
            val compSession =
                session.copy(
                    status = RestoreSessionStatus.COMPENSATING,
                    operations = executedOps,
                )
            restoreRepository.saveSession(compSession)
            val compResult = compensationManager.compensate(executedOps)
            val status =
                if (compResult.allCompensated) RestoreSessionStatus.COMPENSATED
                else RestoreSessionStatus.COMPENSATION_FAILED
            compSession.copy(
                status = status,
                completedAt = System.currentTimeMillis(),
                operations = compResult.updatedOperations,
                summaryMessage =
                    if (compResult.allCompensated)
                        "Halted on error ($failureReason) and compensated completed writes."
                    else
                        "Halted on error ($failureReason); compensation rollback was incomplete.",
            )
          }
        }

    restoreRepository.saveSession(finalSession)
    historyRepository.recordActivity(
        ActivityRecord(
            id = "act-${UUID.randomUUID()}",
            timestamp = System.currentTimeMillis(),
            type =
                when (finalSession.status) {
                  RestoreSessionStatus.COMPLETED -> ActivityType.RESTORE_COMPLETED
                  RestoreSessionStatus.COMPENSATED -> ActivityType.RESTORE_COMPENSATED
                  else -> ActivityType.RESTORE_FAILED
                },
            title = "Restore session (${finalSession.status.name})",
            status = finalSession.status.name,
            relatedSnapshotId = plan.targetSnapshotId,
            relatedSessionId = finalSession.sessionId,
            details = finalSession.summaryMessage,
        )
    )
    return finalSession
  }
}
