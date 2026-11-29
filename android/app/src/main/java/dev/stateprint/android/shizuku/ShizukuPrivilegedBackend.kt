package dev.stateprint.android.shizuku

import android.content.Context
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
import dev.stateprint.android.domain.model.SettingValueType
import dev.stateprint.android.domain.model.ShizukuStatus
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.repository.PrivilegedBackend
import dev.stateprint.android.domain.repository.PrivilegedOperationOutcome
import dev.stateprint.android.domain.repository.PrivilegedRuntimeInfo
import dev.stateprint.android.privileged.AppOpsBackend
import dev.stateprint.android.privileged.CapabilityDetector
import dev.stateprint.android.privileged.PackageInspectionBackend
import dev.stateprint.android.privileged.SystemSettingsBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Production PrivilegedBackend backed by Shizuku UserService AIDL IPC,
 * with honest normal-app read-only probing when Shizuku is not connected.
 */
class ShizukuPrivilegedBackend(
    private val context: Context,
    private val shizukuManager: ShizukuManager,
) : PrivilegedBackend {

  private val localSettingsBackend by lazy { SystemSettingsBackend(context) }
  private val localPackageBackend by lazy { PackageInspectionBackend(context) }
  private val localCapabilityDetector by lazy {
    CapabilityDetector(context, localSettingsBackend, localPackageBackend)
  }

  override suspend fun getShizukuStatus(): ShizukuStatus =
      withContext(Dispatchers.IO) { shizukuManager.refreshStatus() }

  override suspend fun getRuntimeInfo(): PrivilegedRuntimeInfo =
      withContext(Dispatchers.IO) {
        val svc =
            shizukuManager.getConnectedServiceOrNull()
                ?: throw StateprintException(
                    StateprintErrorCode.USER_SERVICE_UNAVAILABLE,
                    "Privileged UserService is not connected.",
                )
        val obj = JSONObject(svc.getRuntimeInfo())
        PrivilegedRuntimeInfo(
            uid = obj.getInt("uid"),
            pid = obj.getInt("pid"),
            serverVersion = shizukuManager.refreshStatus().serverVersion,
            sdkLevel = obj.getInt("sdkLevel"),
            selinuxEnforcing =
                if (obj.isNull("selinuxEnforcing")) null else obj.getBoolean("selinuxEnforcing"),
        )
      }

  override suspend fun getCapabilities(): CapabilityReport =
      withContext(Dispatchers.IO) {
        val svc = shizukuManager.getConnectedServiceOrNull()
        if (svc == null) {
          return@withContext localCapabilityDetector.detect()
        }
        val obj = JSONObject(svc.getCapabilities())
        val arr = obj.getJSONArray("capabilities")
        val list =
            (0 until arr.length()).map { idx ->
              val item = arr.getJSONObject(idx)
              Capability(
                  id = item.getString("id"),
                  name = item.getString("name"),
                  category = item.getString("category"),
                  available = item.getBoolean("available"),
                  readable = item.getBoolean("readable"),
                  writable = item.getBoolean("writable"),
                  restorable = item.getBoolean("restorable"),
                  executionIdentity = ExecutionIdentity.valueOf(item.getString("executionIdentity")),
                  minimumAndroidVersion = item.getInt("minimumAndroidVersion"),
                  maximumAndroidVersion =
                      if (item.isNull("maximumAndroidVersion")) null
                      else item.getInt("maximumAndroidVersion"),
                  tested = item.getBoolean("tested"),
                  reason = item.getString("reason"),
                  riskLevel = RiskLevel.valueOf(item.getString("riskLevel")),
                  requiredPermission = item.getString("requiredPermission"),
              )
            }
        CapabilityReport(
            schemaVersion = obj.optInt("schemaVersion", 1),
            inspectedAt = obj.getLong("inspectedAt"),
            executionUid = obj.getInt("executionUid"),
            executionIdentity = ExecutionIdentity.valueOf(obj.getString("executionIdentity")),
            capabilities = list,
        )
      }

  override suspend fun inspectSystemSettings(categoryId: String): List<SettingRecord> =
      withContext(Dispatchers.IO) {
        val svc = shizukuManager.getConnectedServiceOrNull()
        val status = shizukuManager.refreshStatus()
        val hasWritePriv =
            svc != null &&
                (status.identity == ExecutionIdentity.SHELL ||
                    status.identity == ExecutionIdentity.ROOT)
        // Fast native ContentResolver reads (~1ms vs 7 subprocesses in :privileged), preserving
        // honest write/restore privilege derived from live UserService UID.
        val local = localSettingsBackend.inspectAll(overrideWritePrivilege = hasWritePriv)
        if (svc == null || local.none { it.captureStatus == CaptureStatus.FAILED }) {
          return@withContext local
        }
        val obj = JSONObject(svc.inspectSystemSettings(categoryId, ""))
        val arr = obj.getJSONArray("settings")
        (0 until arr.length()).map { idx ->
          val item = arr.getJSONObject(idx)
          SettingRecord(
              id = item.getString("id"),
              label = item.getString("label"),
              namespace =
                  SettingNamespace.fromWire(item.getString("namespace")) ?: SettingNamespace.GLOBAL,
              key = item.getString("key"),
              valueType = SettingValueType.valueOf(item.getString("valueType")),
              normalizedValue =
                  if (item.isNull("normalizedValue")) null else item.getString("normalizedValue"),
              rawValue = if (item.isNull("rawValue")) null else item.getString("rawValue"),
              unit = item.getString("unit"),
              captureStatus = CaptureStatus.valueOf(item.getString("captureStatus")),
              readable = item.getBoolean("readable"),
              writable = item.getBoolean("writable"),
              restorable = item.getBoolean("restorable"),
              reason = if (item.isNull("reason")) null else item.getString("reason"),
          )
        }
      }

  override suspend fun readSettingValue(namespace: SettingNamespace, key: String): String? =
      withContext(Dispatchers.IO) {
        val settings = inspectSystemSettings("ALL")
        settings.firstOrNull { it.namespace == namespace && it.key == key }?.normalizedValue
      }

  override suspend fun inspectPackages(cursor: String?, pageSize: Int): PackageInventoryPage =
      withContext(Dispatchers.IO) {
        // Main app holds QUERY_ALL_PACKAGES and MATCH_DISABLED_COMPONENTS, avoiding Binder limits
        // and Shizuku systemContext AttributionSource stalls when loading package labels.
        localPackageBackend.inspectPackages(cursor, pageSize)
      }

  override suspend fun inspectAppOps(packageName: String): List<AppOpRecord> =
      withContext(Dispatchers.IO) {
        val svc =
            shizukuManager.getConnectedServiceOrNull()
                ?: throw StateprintException(
                    StateprintErrorCode.USER_SERVICE_UNAVAILABLE,
                    "Read-only AppOps inspection requires an active Shizuku UserService.",
                )
        val obj = JSONObject(svc.inspectAppOps(packageName))
        if (obj.has("success") && !obj.getBoolean("success")) {
          throw StateprintException(
              StateprintErrorCode.valueOf(obj.optString("errorCode", "OPERATION_FAILED")),
              obj.optString("message", "AppOps inspection failed"),
          )
        }
        val arr = obj.getJSONArray("records")
        (0 until arr.length()).map { idx ->
          val item = arr.getJSONObject(idx)
          AppOpRecord(
              packageName = item.getString("packageName"),
              operationId = item.getString("operationId"),
              mode = AppOpMode.valueOf(item.getString("mode")),
              rawMode = item.getString("rawMode"),
              captureStatus = CaptureStatus.valueOf(item.getString("captureStatus")),
              observedAt = item.getLong("observedAt"),
              source = item.getString("source"),
              compatibilityNote =
                  if (item.isNull("compatibilityNote")) null
                  else item.getString("compatibilityNote"),
          )
        }
      }

  override suspend fun applyAllowedSetting(
      operationId: String,
      value: String,
      expectedCurrentValue: String?,
  ): PrivilegedOperationOutcome =
      withContext(Dispatchers.IO) {
        val svc =
            shizukuManager.getConnectedServiceOrNull()
                ?: throw StateprintException(
                    StateprintErrorCode.USER_SERVICE_UNAVAILABLE,
                    "Privileged UserService disconnected before applying setting.",
                )
        val obj =
            JSONObject(
                svc.applyAllowedSetting(operationId, value, expectedCurrentValue ?: "__UNSET__")
            )
        PrivilegedOperationOutcome(
            success = obj.getBoolean("success"),
            operationId = obj.getString("operationId"),
            observedValue =
                if (obj.isNull("observedValue")) null else obj.getString("observedValue"),
            errorCode = if (obj.isNull("errorCode")) null else obj.getString("errorCode"),
            message = obj.getString("message"),
        )
      }

  override suspend fun verifyOperation(
      operationId: String,
      expectedValue: String,
  ): PrivilegedOperationOutcome =
      withContext(Dispatchers.IO) {
        val svc =
            shizukuManager.getConnectedServiceOrNull()
                ?: throw StateprintException(
                    StateprintErrorCode.USER_SERVICE_UNAVAILABLE,
                    "Privileged UserService disconnected before verifying setting.",
                )
        val obj = JSONObject(svc.verifyOperation(operationId, expectedValue))
        PrivilegedOperationOutcome(
            success = obj.getBoolean("success"),
            operationId = obj.getString("operationId"),
            observedValue =
                if (obj.isNull("observedValue")) null else obj.getString("observedValue"),
            errorCode = if (obj.isNull("errorCode")) null else obj.getString("errorCode"),
            message = obj.getString("message"),
        )
      }

  fun collectDeviceRolesSummary(): Map<String, String> = localPackageBackend.collectDeviceRolesSummary()
}
