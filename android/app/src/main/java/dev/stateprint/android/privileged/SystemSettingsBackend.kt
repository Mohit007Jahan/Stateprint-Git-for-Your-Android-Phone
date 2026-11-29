package dev.stateprint.android.privileged

import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.policy.AllowlistedSettingSpec
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy

class SystemSettingsBackend(private val context: Context?) {

  fun readRawSetting(namespace: SettingNamespace, key: String): Pair<String?, String?> {
    val resolver = context?.contentResolver
    if (resolver != null) {
      try {
        val direct =
            when (namespace) {
              SettingNamespace.GLOBAL -> Settings.Global.getString(resolver, key)
              SettingNamespace.SYSTEM -> Settings.System.getString(resolver, key)
              SettingNamespace.SECURE -> Settings.Secure.getString(resolver, key)
            }
        if (direct != null) {
          return direct to null
        }
        // In the app process (UID > 2000), ContentResolver returning null without SecurityException
        // means the key is legitimately unset; avoid spawning blocked `/system/bin/settings` processes.
        if (Process.myUid() > 2000) {
          return null to null
        }
      } catch (_: Throwable) {
        // Fall through to safe privileged `settings get` command.
      }
    }

    return try {
      val args = SafeOperationRegistry.buildReadSettingArgs(namespace, key)
      val exec = SafeCommandExecutor.execute(args)
      when {
        exec.timedOut -> null to "Timed out reading $namespace/$key"
        exec.exitCode != 0 -> null to (exec.stderr.ifEmpty { "Exit code ${exec.exitCode}" })
        exec.stdout.isEmpty() || exec.stdout.equals("null", ignoreCase = true) -> null to null
        else -> exec.stdout to null
      }
    } catch (t: Throwable) {
      null to (t.message ?: "Read failure")
    }
  }

  fun inspectAll(overrideWritePrivilege: Boolean? = null): List<SettingRecord> {
    val uid = Process.myUid()
    val hasWritePrivilege = overrideWritePrivilege ?: (uid == 0 || uid == 2000)
    return RestoreAllowlistPolicy.specs.map { spec ->
      inspectSingle(spec, hasWritePrivilege)
    }
  }

  private fun inspectSingle(
      spec: AllowlistedSettingSpec,
      hasWritePrivilege: Boolean,
  ): SettingRecord {
    if (Build.VERSION.SDK_INT < spec.minApi ||
        (spec.maxApi != null && Build.VERSION.SDK_INT > spec.maxApi)
    ) {
      return SettingRecord(
          id = spec.id,
          label = spec.label,
          namespace = spec.namespace,
          key = spec.key,
          valueType = spec.valueType,
          normalizedValue = null,
          rawValue = null,
          unit = spec.unit,
          captureStatus = CaptureStatus.UNSUPPORTED,
          readable = false,
          writable = false,
          restorable = false,
          reason = "Unsupported on Android API ${Build.VERSION.SDK_INT}",
      )
    }

    val (raw, error) = readRawSetting(spec.namespace, spec.key)
    if (error != null) {
      return SettingRecord(
          id = spec.id,
          label = spec.label,
          namespace = spec.namespace,
          key = spec.key,
          valueType = spec.valueType,
          normalizedValue = null,
          rawValue = null,
          unit = spec.unit,
          captureStatus = CaptureStatus.FAILED,
          readable = false,
          writable = false,
          restorable = false,
          reason = error,
      )
    }

    if (raw == null) {
      return SettingRecord(
          id = spec.id,
          label = spec.label,
          namespace = spec.namespace,
          key = spec.key,
          valueType = spec.valueType,
          normalizedValue = null,
          rawValue = null,
          unit = spec.unit,
          captureStatus = CaptureStatus.UNAVAILABLE,
          readable = true,
          writable = hasWritePrivilege && spec.restoreEnabledInMvp,
          restorable = hasWritePrivilege && spec.restoreEnabledInMvp,
          reason = "Setting key is currently unset on device (default interpretation: ${spec.defaultInterpretation})",
      )
    }

    val normalized = RestoreAllowlistPolicy.normalizeAndValidate(spec, raw)
    return SettingRecord(
        id = spec.id,
        label = spec.label,
        namespace = spec.namespace,
        key = spec.key,
        valueType = spec.valueType,
        normalizedValue = normalized,
        rawValue = raw,
        unit = spec.unit,
        captureStatus = if (normalized != null) CaptureStatus.CAPTURED else CaptureStatus.FAILED,
        readable = true,
        writable = hasWritePrivilege && spec.restoreEnabledInMvp,
        restorable = hasWritePrivilege && spec.restoreEnabledInMvp,
        reason = if (normalized == null) "Observed value '$raw' failed normalization" else null,
    )
  }

  fun applyAllowedSetting(
      operationId: String,
      value: String,
      expectedCurrentValue: String?,
  ): OperationResultJson {
    val uid = Process.myUid()
    if (uid != 0 && uid != 2000) {
      return OperationResultJson(
          success = false,
          operationId = operationId,
          errorCode = StateprintErrorCode.PRIVILEGE_INSUFFICIENT,
          message = "Privileged write requires shell (UID 2000) or root (UID 0); current UID=$uid",
      )
    }

    val (spec, args) = SafeOperationRegistry.buildWriteSettingArgs(operationId, value)
    val targetNormalized = args.last()

    // Optimistic concurrency check immediately prior to write
    val (currentRaw, readErr) = readRawSetting(spec.namespace, spec.key)
    if (readErr != null) {
      return OperationResultJson(
          success = false,
          operationId = operationId,
          errorCode = StateprintErrorCode.OPERATION_FAILED,
          message = "Unable to read current value prior to write: $readErr",
      )
    }
    val currentNormalized = RestoreAllowlistPolicy.normalizeAndValidate(spec, currentRaw)
    if (expectedCurrentValue != null && expectedCurrentValue.isNotEmpty()) {
      if (expectedCurrentValue == "__UNSET__") {
        if (currentNormalized != null) {
          return OperationResultJson(
              success = false,
              operationId = operationId,
              observedValue = currentNormalized,
              errorCode = StateprintErrorCode.CONCURRENT_MODIFICATION,
              message = "Concurrent modification: planned unset, actual '$currentNormalized'",
          )
        }
      } else {
        val expectedNormalized =
            RestoreAllowlistPolicy.normalizeAndValidate(spec, expectedCurrentValue)
                ?: expectedCurrentValue
        if (currentNormalized != expectedNormalized) {
          return OperationResultJson(
              success = false,
              operationId = operationId,
              observedValue = currentNormalized ?: currentRaw,
              errorCode = StateprintErrorCode.CONCURRENT_MODIFICATION,
              message =
                  "Concurrent modification: planned current '$expectedNormalized', actual '$currentNormalized'",
          )
        }
      }
    }

    val exec = SafeCommandExecutor.execute(args)
    if (exec.timedOut) {
      return OperationResultJson(
          success = false,
          operationId = operationId,
          observedValue = currentNormalized,
          errorCode = StateprintErrorCode.OPERATION_TIMEOUT,
          message = exec.stderr,
      )
    }
    if (exec.exitCode != 0) {
      return OperationResultJson(
          success = false,
          operationId = operationId,
          observedValue = currentNormalized,
          errorCode = StateprintErrorCode.OPERATION_FAILED,
          message = exec.stderr.ifEmpty { "settings put exited with ${exec.exitCode}" },
      )
    }

    return verifyOperation(operationId, targetNormalized)
  }

  fun verifyOperation(operationId: String, expectedValue: String): OperationResultJson {
    val spec =
        RestoreAllowlistPolicy.findById(operationId)
            ?: return OperationResultJson(
                success = false,
                operationId = operationId,
                errorCode = StateprintErrorCode.INVALID_ARGUMENT,
                message = "Unknown operationId: $operationId",
            )
    val expectedNormalized =
        RestoreAllowlistPolicy.normalizeAndValidate(spec, expectedValue) ?: expectedValue
    val (readBackRaw, err) = readRawSetting(spec.namespace, spec.key)
    if (err != null) {
      return OperationResultJson(
          success = false,
          operationId = operationId,
          errorCode = StateprintErrorCode.VERIFICATION_FAILED,
          message = "Read-back failed: $err",
      )
    }
    val observedNormalized = RestoreAllowlistPolicy.normalizeAndValidate(spec, readBackRaw)
    val matches = observedNormalized == expectedNormalized
    return OperationResultJson(
        success = matches,
        operationId = operationId,
        observedValue = observedNormalized ?: readBackRaw,
        errorCode = if (matches) null else StateprintErrorCode.VERIFICATION_FAILED,
        message =
            if (matches) "Verified read-back value '$observedNormalized'"
            else "Expected '$expectedNormalized' but read back '$observedNormalized'",
    )
  }
}
