package dev.stateprint.android.restore

import dev.stateprint.android.domain.model.RestoreOperation
import dev.stateprint.android.domain.model.RestoreOperationStatus
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.repository.PrivilegedBackend

data class CompensationOutcome(
    val updatedOperations: List<RestoreOperation>,
    val allCompensated: Boolean,
)

class CompensationManager(
    private val backend: PrivilegedBackend,
    private val verifier: RestoreVerifier,
) {
  /**
   * Attempts to restore previously verified operations back to their recorded previousValue
   * in reverse order, verifying each compensated write.
   */
  suspend fun compensate(completedOps: List<RestoreOperation>): CompensationOutcome {
    var allOk = true
    val updated = completedOps.toMutableList()

    for (idx in updated.indices.reversed()) {
      val op = updated[idx]
      if (op.executionResult != RestoreOperationStatus.VERIFIED) continue
      val prev = op.previousValue
      if (prev == null) {
        allOk = false
        updated[idx] =
            op.copy(
                executionResult = RestoreOperationStatus.COMPENSATION_FAILED,
                compensationResult = "Cannot compensate unset previous value",
                errorCode = StateprintErrorCode.ROLLBACK_INCOMPLETE,
                updatedAt = System.currentTimeMillis(),
            )
        continue
      }

      try {
        val rollback = backend.applyAllowedSetting(op.settingKey, prev, op.targetValue)
        if (!rollback.success) {
          allOk = false
          updated[idx] =
              op.copy(
                  executionResult = RestoreOperationStatus.COMPENSATION_FAILED,
                  finalValue = rollback.observedValue,
                  compensationResult = "Rollback write failed: ${rollback.message}",
                  errorCode = StateprintErrorCode.ROLLBACK_INCOMPLETE,
                  updatedAt = System.currentTimeMillis(),
              )
          continue
        }
        val verifyRollback = verifier.verify(op.settingKey, prev)
        if (verifyRollback.success) {
          updated[idx] =
              op.copy(
                  executionResult = RestoreOperationStatus.COMPENSATED,
                  finalValue = verifyRollback.observedValue,
                  compensationResult = "Compensated and verified back to '$prev'",
                  updatedAt = System.currentTimeMillis(),
              )
        } else {
          allOk = false
          updated[idx] =
              op.copy(
                  executionResult = RestoreOperationStatus.COMPENSATION_FAILED,
                  finalValue = verifyRollback.observedValue,
                  compensationResult = "Rollback verification mismatch: ${verifyRollback.message}",
                  errorCode = StateprintErrorCode.ROLLBACK_INCOMPLETE,
                  updatedAt = System.currentTimeMillis(),
              )
        }
      } catch (t: Throwable) {
        allOk = false
        updated[idx] =
            op.copy(
                executionResult = RestoreOperationStatus.COMPENSATION_FAILED,
                compensationResult = "Compensation interrupted: ${t.message}",
                errorCode = StateprintErrorCode.ROLLBACK_INCOMPLETE,
                updatedAt = System.currentTimeMillis(),
            )
      }
    }

    return CompensationOutcome(updatedOperations = updated, allCompensated = allOk)
  }
}
