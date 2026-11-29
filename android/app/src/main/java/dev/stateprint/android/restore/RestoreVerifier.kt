package dev.stateprint.android.restore

import dev.stateprint.android.domain.repository.PrivilegedBackend
import dev.stateprint.android.domain.repository.PrivilegedOperationOutcome

class RestoreVerifier(private val backend: PrivilegedBackend) {
  suspend fun verify(operationId: String, expectedValue: String): PrivilegedOperationOutcome {
    return backend.verifyOperation(operationId, expectedValue)
  }
}
