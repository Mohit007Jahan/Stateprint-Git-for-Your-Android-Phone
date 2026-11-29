package dev.stateprint.android.privileged

import android.content.Context
import android.os.Build
import android.os.Process
import dev.stateprint.android.domain.model.StateprintErrorCode
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class PrivilegedServiceController(private val context: Context?) {
  private val settingsBackend = SystemSettingsBackend(context)
  private val packageBackend = PackageInspectionBackend(context)
  private val appOpsBackend = AppOpsBackend()
  private val capabilityDetector =
      CapabilityDetector(context, settingsBackend, packageBackend)
  private val cancelledOperations = ConcurrentHashMap.newKeySet<String>()

  fun getRuntimeInfoJson(): String {
    val getenforceResult =
        try {
          val exec = SafeCommandExecutor.execute(SafeOperationRegistry.buildGetEnforceArgs(), 2_000L)
          if (exec.exitCode == 0) exec.stdout else null
        } catch (_: Throwable) {
          null
        }
    return JSONObject()
        .apply {
          put("schemaVersion", 1)
          put("uid", Process.myUid())
          put("pid", Process.myPid())
          put("sdkLevel", Build.VERSION.SDK_INT)
          put("selinuxEnforcing", getenforceResult?.equals("Enforcing", ignoreCase = true))
        }
        .toString()
  }

  fun getCapabilitiesJson(): String {
    val report = capabilityDetector.detect()
    val arr = JSONArray()
    for (cap in report.capabilities) {
      arr.put(
          JSONObject().apply {
            put("id", cap.id)
            put("name", cap.name)
            put("category", cap.category)
            put("available", cap.available)
            put("readable", cap.readable)
            put("writable", cap.writable)
            put("restorable", cap.restorable)
            put("executionIdentity", cap.executionIdentity.name)
            put("minimumAndroidVersion", cap.minimumAndroidVersion)
            put("maximumAndroidVersion", cap.maximumAndroidVersion ?: JSONObject.NULL)
            put("tested", cap.tested)
            put("reason", cap.reason)
            put("riskLevel", cap.riskLevel.name)
            put("requiredPermission", cap.requiredPermission)
          }
      )
    }
    return JSONObject()
        .apply {
          put("schemaVersion", report.schemaVersion)
          put("inspectedAt", report.inspectedAt)
          put("executionUid", report.executionUid)
          put("executionIdentity", report.executionIdentity.name)
          put("capabilities", arr)
        }
        .toString()
  }

  fun inspectSystemSettingsJson(category: String?, cursor: String?): String {
    val records = settingsBackend.inspectAll()
    val arr = JSONArray()
    for (rec in records) {
      arr.put(
          JSONObject().apply {
            put("id", rec.id)
            put("label", rec.label)
            put("namespace", rec.namespace.androidName)
            put("key", rec.key)
            put("valueType", rec.valueType.name)
            put("normalizedValue", rec.normalizedValue ?: JSONObject.NULL)
            put("rawValue", rec.rawValue ?: JSONObject.NULL)
            put("unit", rec.unit)
            put("captureStatus", rec.captureStatus.name)
            put("readable", rec.readable)
            put("writable", rec.writable)
            put("restorable", rec.restorable)
            put("reason", rec.reason ?: JSONObject.NULL)
          }
      )
    }
    return JSONObject()
        .apply {
          put("schemaVersion", 1)
          put("category", category ?: "ALL")
          put("settings", arr)
        }
        .toString()
  }

  fun inspectPackagesJson(cursor: String?, pageSize: Int): String {
    val page = packageBackend.inspectPackages(cursor, pageSize)
    val arr = JSONArray()
    for (pkg in page.packages) {
      arr.put(
          JSONObject().apply {
            put("packageName", pkg.packageName)
            put("label", pkg.label)
            put("versionName", pkg.versionName)
            put("versionCode", pkg.versionCode)
            put("isSystemApp", pkg.isSystemApp)
            put("enabled", pkg.enabled)
            put("installedForCurrentUser", pkg.installedForCurrentUser)
            put("protectedPackage", pkg.protectedPackage)
            put("protectionReason", pkg.protectionReason ?: JSONObject.NULL)
            put("captureStatus", pkg.captureStatus.name)
          }
      )
    }
    return JSONObject()
        .apply {
          put("schemaVersion", page.schemaVersion)
          put("packages", arr)
          put("nextCursor", page.nextCursor ?: JSONObject.NULL)
          put("totalObserved", page.totalObserved)
          put("complete", page.complete)
          put("warning", page.warning ?: JSONObject.NULL)
        }
        .toString()
  }

  fun inspectAppOpsJson(packageName: String?): String {
    if (packageName.isNullOrBlank()) {
      return OperationResultJson(
              success = false,
              operationId = "appops",
              errorCode = StateprintErrorCode.INVALID_ARGUMENT,
              message = "Package name is required",
          )
          .toJsonString()
    }
    val records = appOpsBackend.inspectAppOps(packageName)
    val arr = JSONArray()
    for (rec in records) {
      arr.put(
          JSONObject().apply {
            put("packageName", rec.packageName)
            put("operationId", rec.operationId)
            put("mode", rec.mode.name)
            put("rawMode", rec.rawMode)
            put("captureStatus", rec.captureStatus.name)
            put("observedAt", rec.observedAt)
            put("source", rec.source)
            put("compatibilityNote", rec.compatibilityNote ?: JSONObject.NULL)
          }
      )
    }
    return JSONObject()
        .apply {
          put("schemaVersion", 1)
          put("packageName", packageName)
          put("records", arr)
        }
        .toString()
  }

  fun applyAllowedSettingJson(
      operationId: String?,
      value: String?,
      expectedCurrentValue: String?,
  ): String {
    val opId = operationId ?: ""
    if (cancelledOperations.remove(opId)) {
      return OperationResultJson(
              success = false,
              operationId = opId,
              errorCode = StateprintErrorCode.OPERATION_FAILED,
              message = "Operation was cancelled before execution",
          )
          .toJsonString()
    }
    return try {
      settingsBackend
          .applyAllowedSetting(opId, value ?: "", expectedCurrentValue)
          .toJsonString()
    } catch (t: Throwable) {
      val code =
          (t as? dev.stateprint.android.domain.model.StateprintException)?.code
              ?: StateprintErrorCode.OPERATION_FAILED
      OperationResultJson(
              success = false,
              operationId = opId,
              errorCode = code,
              message = t.message ?: "Apply failed",
          )
          .toJsonString()
    }
  }

  fun verifyOperationJson(operationId: String?, expectedValue: String?): String {
    return settingsBackend
        .verifyOperation(operationId ?: "", expectedValue ?: "")
        .toJsonString()
  }

  fun cancelOperationJson(operationId: String?): String {
    val opId = operationId ?: ""
    if (opId.isNotEmpty()) {
      cancelledOperations.add(opId)
    }
    return OperationResultJson(
            success = true,
            operationId = opId,
            message = "Cancellation recorded",
        )
        .toJsonString()
  }
}
