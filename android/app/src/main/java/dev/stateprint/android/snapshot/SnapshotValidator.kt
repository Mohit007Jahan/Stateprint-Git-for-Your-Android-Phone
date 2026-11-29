package dev.stateprint.android.snapshot

import dev.stateprint.android.domain.model.SnapshotPayload
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException

object SnapshotValidator {
  fun verifyPayloadIntegrity(canonicalJson: String, expectedSha256: String): Boolean {
    val actual = SnapshotHasher.sha256Hex(canonicalJson)
    return actual.equals(expectedSha256, ignoreCase = true)
  }

  fun validateParsedPayload(payload: SnapshotPayload) {
    if (payload.schemaVersion < 1) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "Unsupported snapshot payload schemaVersion: ${payload.schemaVersion}",
      )
    }
  }
}
