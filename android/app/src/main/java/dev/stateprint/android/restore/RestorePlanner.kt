package dev.stateprint.android.restore

import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.ExecutionIdentity
import dev.stateprint.android.domain.model.RestorePlan
import dev.stateprint.android.domain.model.RestorePlanEntry
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy
import dev.stateprint.android.domain.policy.RestorePresetPolicy
import dev.stateprint.android.domain.repository.PrivilegedBackend
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class RestorePlanner(
    private val backend: PrivilegedBackend,
    private val currentProfileProvider: () -> DeviceProfile,
) {
  private val activePlans = ConcurrentHashMap<String, RestorePlan>()

  suspend fun buildPlan(
      targetSnapshot: Snapshot,
      selectedOperationIds: Set<String> = emptySet(),
  ): RestorePlan {
    val payload =
        targetSnapshot.payload
            ?: throw StateprintException(
                StateprintErrorCode.ENCRYPTION_ERROR,
                targetSnapshot.decryptionError ?: "Snapshot payload cannot be decrypted.",
            )

    val shizukuStatus = backend.getShizukuStatus()
    val hasWritePrivilege =
        shizukuStatus.serviceReady &&
            (shizukuStatus.identity == ExecutionIdentity.SHELL ||
                shizukuStatus.identity == ExecutionIdentity.ROOT)

    val currentSettings =
        backend.inspectSystemSettings("ALL").associateBy { it.id }

    val currentProfile = currentProfileProvider()
    val compatible =
        currentProfile.compatibilitySignature == targetSnapshot.deviceProfile.compatibilitySignature
    val compatibilityMsg =
        if (compatible) {
          "Matches ${currentProfile.manufacturer} ${currentProfile.model} (API ${currentProfile.sdkLevel})"
        } else {
          "Cross-device/API difference: snapshot from ${targetSnapshot.deviceProfile.manufacturer} ${targetSnapshot.deviceProfile.model} (API ${targetSnapshot.deviceProfile.sdkLevel})"
        }

    val entries =
        payload.settings.map { targetSetting ->
          val spec = RestoreAllowlistPolicy.findById(targetSetting.id)
          val current = currentSettings[targetSetting.id]
          val opId = "op-${UUID.randomUUID()}"

          val (eligible, reason) =
              when {
                spec == null -> false to "Setting is not in the Stateprint allowlist."
                !spec.restoreEnabledInMvp ->
                    false to "Setting restoration is disabled in current MVP release."
                !hasWritePrivilege ->
                    false to
                        "Requires connected Shizuku UserService (UID 2000 or UID 0)."
                targetSetting.captureStatus != CaptureStatus.CAPTURED ||
                    targetSetting.normalizedValue == null ->
                    false to "Snapshot did not capture a valid value (${targetSetting.captureStatus})."
                current?.normalizedValue == targetSetting.normalizedValue ->
                    false to "Device already matches snapshot value (${targetSetting.normalizedValue})."
                RestoreAllowlistPolicy.normalizeAndValidate(spec, targetSetting.normalizedValue) ==
                    null ->
                    false to "Snapshot value failed range/type validation."
                else ->
                    true to
                        "Eligible for allowlisted restore (${current?.normalizedValue ?: "unset"} -> ${targetSetting.normalizedValue})."
              }

          val defaultSelected =
              eligible &&
                  (selectedOperationIds.isEmpty() || targetSetting.id in selectedOperationIds || opId in selectedOperationIds)

          RestorePlanEntry(
              operationId = if (selectedOperationIds.isNotEmpty() && targetSetting.id in selectedOperationIds) opId else opId,
              settingId = targetSetting.id,
              label = targetSetting.label,
              namespace = targetSetting.namespace,
              key = targetSetting.key,
              currentValue = current?.normalizedValue,
              targetValue = targetSetting.normalizedValue,
              eligible = eligible,
              selectedByDefault = defaultSelected,
              conflictDetected = false,
              reason = reason,
          )
        }

    val plan =
        RestorePlan(
            planId = "plan-${UUID.randomUUID()}",
            confirmationToken = "confirm-${UUID.randomUUID()}",
            targetSnapshotId = targetSnapshot.id,
            targetSnapshotName = targetSnapshot.name,
            compatibleDevice = compatible,
            compatibilityMessage = compatibilityMsg,
            safetySnapshotRequired = true,
            entries = entries,
        )
    activePlans[plan.planId] = plan
    return plan
  }

  suspend fun buildPresetPlan(presetId: String): RestorePlan {
    val preset =
        RestorePresetPolicy.findById(presetId)
            ?: throw StateprintException(
                StateprintErrorCode.INVALID_ARGUMENT,
                "Unknown configuration preset '$presetId'.",
            )
    val shizukuStatus = backend.getShizukuStatus()
    val hasWritePrivilege =
        shizukuStatus.serviceReady &&
            (shizukuStatus.identity == ExecutionIdentity.SHELL ||
                shizukuStatus.identity == ExecutionIdentity.ROOT)
    val currentSettings = backend.inspectSystemSettings("ALL").associateBy { it.id }
    val currentProfile = currentProfileProvider()

    val entries =
        preset.targetValuesBySettingId.mapNotNull { (settingId, targetValue) ->
          val spec = RestoreAllowlistPolicy.findById(settingId) ?: return@mapNotNull null
          val current = currentSettings[settingId]
          val normalizedTarget =
              RestoreAllowlistPolicy.normalizeAndValidate(spec, targetValue)
                  ?: return@mapNotNull null
          val (eligible, reason) =
              when {
                !spec.restoreEnabledInMvp ->
                    false to "Setting restoration is disabled in current MVP release."
                !hasWritePrivilege ->
                    false to "Requires connected Shizuku UserService (UID 2000 or UID 0)."
                current?.normalizedValue == normalizedTarget ->
                    false to "Device already matches preset value ($normalizedTarget)."
                else ->
                    true to
                        "Eligible for preset write (${current?.normalizedValue ?: "unset"} -> $normalizedTarget)."
              }
          RestorePlanEntry(
              operationId = "op-${UUID.randomUUID()}",
              settingId = spec.id,
              label = spec.label,
              namespace = spec.namespace,
              key = spec.key,
              currentValue = current?.normalizedValue,
              targetValue = normalizedTarget,
              eligible = eligible,
              selectedByDefault = eligible,
              conflictDetected = false,
              reason = reason,
          )
        }

    val plan =
        RestorePlan(
            planId = "plan-${UUID.randomUUID()}",
            confirmationToken = "confirm-${UUID.randomUUID()}",
            targetSnapshotId = "preset-${preset.id}",
            targetSnapshotName = preset.title,
            compatibleDevice = true,
            compatibilityMessage =
                "Curated profile for ${currentProfile.manufacturer} ${currentProfile.model} (API ${currentProfile.sdkLevel})",
            safetySnapshotRequired = true,
            entries = entries,
        )
    activePlans[plan.planId] = plan
    return plan
  }

  fun consumeVerifiedPlan(planId: String, confirmationToken: String): RestorePlan {
    val plan =
        activePlans[planId]
            ?: throw StateprintException(
                StateprintErrorCode.INVALID_ARGUMENT,
                "Restore plan '$planId' has expired or does not exist. Rebuild preview.",
            )
    if (plan.confirmationToken != confirmationToken) {
      throw StateprintException(
          StateprintErrorCode.VALIDATION_FAILED,
          "Invalid restore confirmation token.",
      )
    }
    activePlans.remove(planId)
    return plan
  }
}
