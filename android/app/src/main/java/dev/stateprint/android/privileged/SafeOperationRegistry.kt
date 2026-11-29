package dev.stateprint.android.privileged

import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.policy.AllowlistedSettingSpec
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy
import dev.stateprint.android.domain.validation.DomainValidators

/**
 * Fixed command argument builders for privileged UserService operations.
 * Never constructs shell strings or passes expressions to sh -c.
 */
object SafeOperationRegistry {
  fun buildReadSettingArgs(namespace: SettingNamespace, key: String): List<String> {
    val spec =
        RestoreAllowlistPolicy.findByNamespaceAndKey(namespace, key)
            ?: throw StateprintException(
                StateprintErrorCode.INVALID_ARGUMENT,
                "Setting $namespace/$key is outside the Stateprint allowlist.",
            )
    return listOf("settings", "get", spec.namespace.androidName, spec.key)
  }

  fun buildWriteSettingArgs(operationId: String, rawValue: String): Pair<AllowlistedSettingSpec, List<String>> {
    val spec =
        RestoreAllowlistPolicy.findById(operationId)
            ?: throw StateprintException(
                StateprintErrorCode.INVALID_ARGUMENT,
                "Operation $operationId is outside the Stateprint allowlist.",
            )
    if (!spec.restoreEnabledInMvp) {
      throw StateprintException(
          StateprintErrorCode.CAPABILITY_UNAVAILABLE,
          "Setting ${spec.label} is not enabled for restoration in MVP.",
      )
    }
    val normalized =
        RestoreAllowlistPolicy.normalizeAndValidate(spec, rawValue)
            ?: throw StateprintException(
                StateprintErrorCode.VALIDATION_FAILED,
                "Value '$rawValue' failed range/type validation for ${spec.label}.",
            )
    return spec to listOf("settings", "put", spec.namespace.androidName, spec.key, normalized)
  }

  fun buildAppOpsGetArgs(packageName: String): List<String> {
    val validPkg = DomainValidators.validatePackageName(packageName)
    return listOf("cmd", "appops", "get", validPkg)
  }

  fun buildGetEnforceArgs(): List<String> = listOf("getenforce")
}
