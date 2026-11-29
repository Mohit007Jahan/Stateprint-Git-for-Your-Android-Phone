package dev.stateprint.android.diff

import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.DiffChangeType

object DiffClassifier {
  fun classify(
      statusA: CaptureStatus?,
      valA: String?,
      statusB: CaptureStatus?,
      valB: String?,
  ): DiffChangeType {
    if (statusA == CaptureStatus.UNSUPPORTED || statusB == CaptureStatus.UNSUPPORTED) {
      return DiffChangeType.UNSUPPORTED
    }
    if (statusA == CaptureStatus.NOT_SELECTED || statusB == CaptureStatus.NOT_SELECTED) {
      return DiffChangeType.NOT_CAPTURED
    }
    if (statusA == CaptureStatus.FAILED || statusB == CaptureStatus.FAILED) {
      return DiffChangeType.UNKNOWN
    }
    if (statusA == null && statusB != null) {
      return if (statusB == CaptureStatus.CAPTURED) DiffChangeType.ADDED else DiffChangeType.UNKNOWN
    }
    if (statusA != null && statusB == null) {
      return if (statusA == CaptureStatus.CAPTURED) DiffChangeType.REMOVED else DiffChangeType.UNKNOWN
    }
    if (statusA == CaptureStatus.UNAVAILABLE && statusB == CaptureStatus.UNAVAILABLE) {
      return DiffChangeType.UNCHANGED
    }
    if (statusA == CaptureStatus.UNAVAILABLE || statusB == CaptureStatus.UNAVAILABLE) {
      return if (valA == valB) DiffChangeType.UNCHANGED else DiffChangeType.MODIFIED
    }
    return if (valA == valB) DiffChangeType.UNCHANGED else DiffChangeType.MODIFIED
  }
}
