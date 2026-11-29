package dev.stateprint.android.domain.validation

import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException

object DomainValidators {
  private val PACKAGE_NAME_REGEX =
      Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")
  private val TAG_REGEX = Regex("^[a-zA-Z0-9._\\- ]{1,32}$")
  private val SNAPSHOT_ID_REGEX = Regex("^[a-zA-Z0-9\\-_]{8,64}$")

  fun validateSnapshotName(name: String): String {
    val trimmed = name.trim()
    if (trimmed.isEmpty() || trimmed.length > 80) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "Snapshot name must be between 1 and 80 characters.",
      )
    }
    return trimmed
  }

  fun validatePackageName(packageName: String): String {
    val trimmed = packageName.trim()
    if (!PACKAGE_NAME_REGEX.matches(trimmed)) {
      throw StateprintException(
          StateprintErrorCode.INVALID_ARGUMENT,
          "Invalid Android package name: $packageName",
      )
    }
    return trimmed
  }

  fun validateTag(tag: String): String {
    val trimmed = tag.trim()
    if (!TAG_REGEX.matches(trimmed)) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "Tag must be 1–32 alphanumeric, space, dot, dash, or underscore characters.",
      )
    }
    return trimmed
  }

  fun validateSnapshotId(id: String): String {
    val trimmed = id.trim()
    if (!SNAPSHOT_ID_REGEX.matches(trimmed)) {
      throw StateprintException(
          StateprintErrorCode.INVALID_ARGUMENT,
          "Invalid snapshot identifier format.",
      )
    }
    return trimmed
  }
}
