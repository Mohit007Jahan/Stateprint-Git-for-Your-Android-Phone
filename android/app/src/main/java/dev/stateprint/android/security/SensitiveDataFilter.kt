package dev.stateprint.android.security

import dev.stateprint.android.domain.model.AppOpRecord
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.PackageRecord
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.SnapshotPayload
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy
import java.util.Locale

/**
 * Enforces strict allowlisting and strips/rejects sensitive fields before persistence or export.
 */
object SensitiveDataFilter {
  private val forbiddenSubstrings =
      listOf(
          "password",
          "passwd",
          "token",
          "secret",
          "private_key",
          "imei",
          "imsi",
          "iccid",
          "serial",
          "android_id",
          "/data/data/",
          "/data/user/",
      )

  fun filterPayload(payload: SnapshotPayload): SnapshotPayload {
    val cleanSettings =
        payload.settings.filter { setting ->
          val spec = RestoreAllowlistPolicy.findByNamespaceAndKey(setting.namespace, setting.key)
          spec != null &&
              spec.id == setting.id &&
              !containsForbiddenToken(setting.rawValue) &&
              !containsForbiddenToken(setting.normalizedValue)
        }
    val cleanPackages =
        payload.packages.map { pkg ->
          pkg.copy(
              label = pkg.label.take(120),
              versionName = pkg.versionName.take(64),
          )
        }
    val cleanAppOps =
        payload.appOps.filter { op ->
          !containsForbiddenToken(op.operationId) && !containsForbiddenToken(op.rawMode)
        }
    return payload.copy(
        settings = cleanSettings,
        packages = cleanPackages,
        appOps = cleanAppOps,
    )
  }

  fun validateDeviceProfile(profile: DeviceProfile): DeviceProfile {
    if (containsForbiddenToken(profile.compatibilitySignature)) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "Device profile compatibility signature contains restricted identifier.",
      )
    }
    return profile
  }

  fun containsForbiddenToken(value: String?): Boolean {
    if (value == null) return false
    val lower = value.lowercase(Locale.US)
    return forbiddenSubstrings.any { it in lower }
  }
}
