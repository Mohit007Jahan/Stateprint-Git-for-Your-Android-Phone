package dev.stateprint.android.domain

import dev.stateprint.android.domain.model.AppOpMode
import dev.stateprint.android.domain.model.AppOpRecord
import dev.stateprint.android.domain.model.Capability
import dev.stateprint.android.domain.model.CapabilityReport
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.ExecutionIdentity
import dev.stateprint.android.domain.model.PackageInventoryPage
import dev.stateprint.android.domain.model.PackageRecord
import dev.stateprint.android.domain.model.RiskLevel
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.ShizukuConnectionState
import dev.stateprint.android.domain.model.ShizukuStatus
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy
import dev.stateprint.android.domain.repository.PrivilegedBackend
import dev.stateprint.android.domain.repository.PrivilegedOperationOutcome
import dev.stateprint.android.domain.repository.PrivilegedRuntimeInfo

/**
 * Isolated test double for PrivilegedBackend. Never shipped in production code paths.
 */
class FakePrivilegedBackend(
    var uid: Int = 2000,
    var connected: Boolean = true,
    var failWriteForOperationId: String? = null,
    var failVerifyForOperationId: String? = null,
    var simulateConcurrentChangeForId: String? = null,
) : PrivilegedBackend {

  val settingsStore =
      mutableMapOf(
          (SettingNamespace.GLOBAL to "window_animation_scale") to "1.0",
          (SettingNamespace.GLOBAL to "transition_animation_scale") to "1.0",
          (SettingNamespace.GLOBAL to "animator_duration_scale") to "1.0",
          (SettingNamespace.SYSTEM to "screen_off_timeout") to "30000",
          (SettingNamespace.SYSTEM to "font_scale") to "1.0",
      )

  val packagesList =
      mutableListOf(
          PackageRecord(
              packageName = "com.android.systemui",
              label = "System UI",
              versionName = "14",
              versionCode = 34L,
              isSystemApp = true,
              enabled = true,
              installedForCurrentUser = true,
              protectedPackage = true,
              protectionReason = "Critical Android system component",
              captureStatus = CaptureStatus.CAPTURED,
          ),
          PackageRecord(
              packageName = "org.example.notes",
              label = "Example Notes",
              versionName = "2.1.0",
              versionCode = 21L,
              isSystemApp = false,
              enabled = true,
              installedForCurrentUser = true,
              protectedPackage = false,
              protectionReason = null,
              captureStatus = CaptureStatus.CAPTURED,
          ),
      )

  val appOpsMap =
      mutableMapOf(
          "org.example.notes" to
              listOf(
                  AppOpRecord(
                      packageName = "org.example.notes",
                      operationId = "POST_NOTIFICATION",
                      mode = AppOpMode.ALLOWED,
                      rawMode = "allow",
                      captureStatus = CaptureStatus.CAPTURED,
                      observedAt = 1_700_000_000_000L,
                      source = "FakePrivilegedBackend",
                  )
              )
      )

  private fun requireConnected() {
    if (!connected) {
      throw StateprintException(
          StateprintErrorCode.SHIZUKU_BINDER_DEAD,
          "Fake Shizuku binder disconnected",
      )
    }
  }

  override suspend fun getShizukuStatus(): ShizukuStatus {
    val identity =
        when {
          !connected -> ExecutionIdentity.NORMAL_APP
          uid == 0 -> ExecutionIdentity.ROOT
          uid == 2000 -> ExecutionIdentity.SHELL
          else -> ExecutionIdentity.NORMAL_APP
        }
    val state =
        when {
          !connected -> ShizukuConnectionState.SERVICE_DISCONNECTED
          uid == 0 || uid == 2000 -> ShizukuConnectionState.SERVICE_READY
          else -> ShizukuConnectionState.PERMISSION_REQUIRED
        }
    return ShizukuStatus(
        state = state,
        installed = true,
        running = connected,
        binderConnected = connected,
        permissionGranted = connected,
        executionUid = uid,
        identity = identity,
        serverVersion = 13,
        suiActive = uid == 0,
        serviceReady = connected,
    )
  }

  override suspend fun getRuntimeInfo(): PrivilegedRuntimeInfo {
    requireConnected()
    return PrivilegedRuntimeInfo(
        uid = uid,
        pid = 4242,
        serverVersion = 13,
        sdkLevel = 34,
        selinuxEnforcing = true,
    )
  }

  override suspend fun getCapabilities(): CapabilityReport {
    val identity =
        if (!connected) ExecutionIdentity.NORMAL_APP
        else if (uid == 0) ExecutionIdentity.ROOT
        else ExecutionIdentity.SHELL
    val caps =
        RestoreAllowlistPolicy.specs.map { spec ->
          Capability(
              id = spec.id,
              name = spec.label,
              category = "SYSTEM_SETTINGS",
              available = connected,
              readable = connected,
              writable = connected && spec.restoreEnabledInMvp,
              restorable = connected && spec.restoreEnabledInMvp,
              executionIdentity = identity,
              minimumAndroidVersion = spec.minApi,
              maximumAndroidVersion = spec.maxApi,
              tested = true,
              reason = if (spec.restoreEnabledInMvp) "Allowlisted and verified" else "Optional unverified",
              riskLevel = if (spec.restoreEnabledInMvp) RiskLevel.LOW else RiskLevel.MODERATE,
              requiredPermission = "android.permission.WRITE_SETTINGS / Shizuku",
          )
        }
    return CapabilityReport(
        inspectedAt = System.currentTimeMillis(),
        executionUid = uid,
        executionIdentity = identity,
        capabilities = caps,
    )
  }

  override suspend fun inspectSystemSettings(categoryId: String): List<SettingRecord> {
    requireConnected()
    return RestoreAllowlistPolicy.specs.map { spec ->
      val raw = settingsStore[spec.namespace to spec.key]
      val normalized = RestoreAllowlistPolicy.normalizeAndValidate(spec, raw)
      SettingRecord(
          id = spec.id,
          label = spec.label,
          namespace = spec.namespace,
          key = spec.key,
          valueType = spec.valueType,
          normalizedValue = normalized,
          rawValue = raw,
          unit = spec.unit,
          captureStatus = if (raw != null) CaptureStatus.CAPTURED else CaptureStatus.UNAVAILABLE,
          readable = true,
          writable = spec.restoreEnabledInMvp,
          restorable = spec.restoreEnabledInMvp,
          reason = if (raw == null) "Unset on device" else null,
      )
    }
  }

  override suspend fun readSettingValue(namespace: SettingNamespace, key: String): String? {
    requireConnected()
    return settingsStore[namespace to key]
  }

  override suspend fun inspectPackages(cursor: String?, pageSize: Int): PackageInventoryPage {
    requireConnected()
    val start = cursor?.toIntOrNull() ?: 0
    val slice = packagesList.drop(start).take(pageSize)
    val next = if (start + slice.size < packagesList.size) (start + slice.size).toString() else null
    return PackageInventoryPage(
        packages = slice,
        nextCursor = next,
        totalObserved = packagesList.size,
        complete = next == null,
    )
  }

  override suspend fun inspectAppOps(packageName: String): List<AppOpRecord> {
    requireConnected()
    return appOpsMap[packageName].orEmpty()
  }

  override suspend fun applyAllowedSetting(
      operationId: String,
      value: String,
      expectedCurrentValue: String?,
  ): PrivilegedOperationOutcome {
    requireConnected()
    val spec =
        RestoreAllowlistPolicy.findById(operationId)
            ?: return PrivilegedOperationOutcome(
                success = false,
                operationId = operationId,
                observedValue = null,
                errorCode = StateprintErrorCode.INVALID_ARGUMENT.name,
                message = "Setting not in allowlist",
            )
    if (!spec.restoreEnabledInMvp) {
      return PrivilegedOperationOutcome(
          success = false,
          operationId = operationId,
          observedValue = settingsStore[spec.namespace to spec.key],
          errorCode = StateprintErrorCode.CAPABILITY_UNAVAILABLE.name,
          message = "Setting disabled for MVP restore",
      )
    }
    val normalized =
        RestoreAllowlistPolicy.normalizeAndValidate(spec, value)
            ?: return PrivilegedOperationOutcome(
                success = false,
                operationId = operationId,
                observedValue = settingsStore[spec.namespace to spec.key],
                errorCode = StateprintErrorCode.VALIDATION_FAILED.name,
                message = "Value out of range",
            )
    if (simulateConcurrentChangeForId == operationId) {
      settingsStore[spec.namespace to spec.key] = "999"
    }
    val current = settingsStore[spec.namespace to spec.key]
    if (expectedCurrentValue != null && current != expectedCurrentValue) {
      return PrivilegedOperationOutcome(
          success = false,
          operationId = operationId,
          observedValue = current,
          errorCode = StateprintErrorCode.CONCURRENT_MODIFICATION.name,
          message = "Concurrent modification detected: expected $expectedCurrentValue, got $current",
      )
    }
    if (failWriteForOperationId == operationId) {
      return PrivilegedOperationOutcome(
          success = false,
          operationId = operationId,
          observedValue = current,
          errorCode = StateprintErrorCode.OPERATION_FAILED.name,
          message = "Simulated write failure",
      )
    }
    if (failVerifyForOperationId != operationId) {
      settingsStore[spec.namespace to spec.key] = normalized
    }
    return PrivilegedOperationOutcome(
        success = true,
        operationId = operationId,
        observedValue = settingsStore[spec.namespace to spec.key],
        message = "Applied",
    )
  }

  override suspend fun verifyOperation(
      operationId: String,
      expectedValue: String,
  ): PrivilegedOperationOutcome {
    requireConnected()
    val spec =
        RestoreAllowlistPolicy.findById(operationId)
            ?: return PrivilegedOperationOutcome(
                success = false,
                operationId = operationId,
                observedValue = null,
                errorCode = StateprintErrorCode.INVALID_ARGUMENT.name,
                message = "Unknown operationId",
            )
    val observed = settingsStore[spec.namespace to spec.key]
    val matches = observed == expectedValue
    return PrivilegedOperationOutcome(
        success = matches,
        operationId = operationId,
        observedValue = observed,
        errorCode = if (matches) null else StateprintErrorCode.VERIFICATION_FAILED.name,
        message = if (matches) "Verified" else "Expected $expectedValue but observed $observed",
    )
  }
}
