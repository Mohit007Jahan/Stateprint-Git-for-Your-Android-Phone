package dev.stateprint.android.snapshot

import dev.stateprint.android.domain.model.AppOpMode
import dev.stateprint.android.domain.model.AppOpRecord
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.PackageRecord
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.SettingValueType
import dev.stateprint.android.domain.model.SnapshotPayload
import org.json.JSONArray
import org.json.JSONObject

/**
 * Deterministic canonical JSON serialization for snapshot payloads.
 * Sorting ensures two identical normalized states generate identical SHA-256 hashes.
 */
object SnapshotSerializer {

  fun serializeSettingsCanonical(settings: List<SettingRecord>): JSONArray {
    val arr = JSONArray()
    settings
        .sortedWith(compareBy({ it.namespace.androidName }, { it.key }, { it.id }))
        .forEach { s ->
          arr.put(
              JSONObject().apply {
                put("id", s.id)
                put("label", s.label)
                put("namespace", s.namespace.androidName)
                put("key", s.key)
                put("valueType", s.valueType.name)
                put("normalizedValue", s.normalizedValue ?: JSONObject.NULL)
                put("rawValue", s.rawValue ?: JSONObject.NULL)
                put("unit", s.unit)
                put("captureStatus", s.captureStatus.name)
                put("readable", s.readable)
                put("writable", s.writable)
                put("restorable", s.restorable)
                put("reason", s.reason ?: JSONObject.NULL)
              }
          )
        }
    return arr
  }

  fun serializePackagesCanonical(packages: List<PackageRecord>): JSONArray {
    val arr = JSONArray()
    packages
        .sortedBy { it.packageName }
        .forEach { p ->
          val permsArr = JSONArray()
          p.grantedDangerousPermissions.sorted().forEach { permsArr.put(it) }
          arr.put(
              JSONObject().apply {
                put("packageName", p.packageName)
                put("label", p.label)
                put("versionName", p.versionName)
                put("versionCode", p.versionCode)
                put("isSystemApp", p.isSystemApp)
                put("enabled", p.enabled)
                put("installedForCurrentUser", p.installedForCurrentUser)
                put("protectedPackage", p.protectedPackage)
                put("protectionReason", p.protectionReason ?: JSONObject.NULL)
                put("captureStatus", p.captureStatus.name)
                if (p.grantedDangerousPermissions.isNotEmpty()) {
                  put("grantedDangerousPermissions", permsArr)
                }
              }
          )
        }
    return arr
  }

  fun serializeAppOpsCanonical(appOps: List<AppOpRecord>): JSONArray {
    val arr = JSONArray()
    appOps
        .sortedWith(compareBy({ it.packageName }, { it.operationId }))
        .forEach { op ->
          arr.put(
              JSONObject().apply {
                put("packageName", op.packageName)
                put("operationId", op.operationId)
                put("mode", op.mode.name)
                put("rawMode", op.rawMode)
                put("captureStatus", op.captureStatus.name)
                put("observedAt", op.observedAt)
                put("source", op.source)
                put("compatibilityNote", op.compatibilityNote ?: JSONObject.NULL)
              }
          )
        }
    return arr
  }

  /**
   * Canonical hash for AppOps omits volatile observation timestamps so unchanged
   * modes hash identically across captures.
   */
  fun canonicalAppOpsHashInput(appOps: List<AppOpRecord>): String {
    val arr = JSONArray()
    appOps
        .sortedWith(compareBy({ it.packageName }, { it.operationId }))
        .forEach { op ->
          arr.put(
              JSONObject().apply {
                put("packageName", op.packageName)
                put("operationId", op.operationId)
                put("mode", op.mode.name)
                put("rawMode", op.rawMode)
                put("captureStatus", op.captureStatus.name)
              }
          )
        }
    return arr.toString()
  }

  fun serializePayload(payload: SnapshotPayload): String {
    return JSONObject()
        .apply {
          put("schemaVersion", payload.schemaVersion)
          put("settings", serializeSettingsCanonical(payload.settings))
          put("packages", serializePackagesCanonical(payload.packages))
          put("appOps", serializeAppOpsCanonical(payload.appOps))
        }
        .toString()
  }

  fun deserializePayload(rawJson: String): SnapshotPayload {
    val obj = JSONObject(rawJson)
    val schemaVersion = obj.optInt("schemaVersion", 1)

    val settingsArr = obj.optJSONArray("settings") ?: JSONArray()
    val settings =
        (0 until settingsArr.length()).map { idx ->
          val item = settingsArr.getJSONObject(idx)
          SettingRecord(
              id = item.getString("id"),
              label = item.getString("label"),
              namespace =
                  SettingNamespace.fromWire(item.getString("namespace"))
                      ?: SettingNamespace.GLOBAL,
              key = item.getString("key"),
              valueType = SettingValueType.valueOf(item.getString("valueType")),
              normalizedValue =
                  if (item.isNull("normalizedValue")) null
                  else item.getString("normalizedValue"),
              rawValue = if (item.isNull("rawValue")) null else item.getString("rawValue"),
              unit = item.optString("unit", ""),
              captureStatus = CaptureStatus.valueOf(item.getString("captureStatus")),
              readable = item.optBoolean("readable", true),
              writable = item.optBoolean("writable", false),
              restorable = item.optBoolean("restorable", false),
              reason = if (item.isNull("reason")) null else item.getString("reason"),
          )
        }

    val packagesArr = obj.optJSONArray("packages") ?: JSONArray()
    val packages =
        (0 until packagesArr.length()).map { idx ->
          val item = packagesArr.getJSONObject(idx)
          val permsArr = item.optJSONArray("grantedDangerousPermissions")
          val perms =
              if (permsArr != null) {
                (0 until permsArr.length()).map { permsArr.getString(it) }
              } else {
                emptyList()
              }
          PackageRecord(
              packageName = item.getString("packageName"),
              label = item.getString("label"),
              versionName = item.optString("versionName", ""),
              versionCode = item.getLong("versionCode"),
              isSystemApp = item.getBoolean("isSystemApp"),
              enabled = item.getBoolean("enabled"),
              installedForCurrentUser = item.optBoolean("installedForCurrentUser", true),
              protectedPackage = item.optBoolean("protectedPackage", false),
              protectionReason =
                  if (item.isNull("protectionReason")) null
                  else item.getString("protectionReason"),
              captureStatus = CaptureStatus.valueOf(item.getString("captureStatus")),
              grantedDangerousPermissions = perms,
          )
        }

    val appOpsArr = obj.optJSONArray("appOps") ?: JSONArray()
    val appOps =
        (0 until appOpsArr.length()).map { idx ->
          val item = appOpsArr.getJSONObject(idx)
          AppOpRecord(
              packageName = item.getString("packageName"),
              operationId = item.getString("operationId"),
              mode = AppOpMode.valueOf(item.getString("mode")),
              rawMode = item.optString("rawMode", ""),
              captureStatus = CaptureStatus.valueOf(item.getString("captureStatus")),
              observedAt = item.optLong("observedAt", 0L),
              source = item.optString("source", "snapshot"),
              compatibilityNote =
                  if (item.isNull("compatibilityNote")) null
                  else item.getString("compatibilityNote"),
          )
        }

    return SnapshotPayload(
        schemaVersion = schemaVersion,
        settings = settings,
        packages = packages,
        appOps = appOps,
    )
  }
}
