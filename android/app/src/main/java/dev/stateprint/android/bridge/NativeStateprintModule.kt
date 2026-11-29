package dev.stateprint.android.bridge

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.facebook.react.bridge.ActivityEventListener
import com.facebook.react.bridge.BaseActivityEventListener
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import dev.stateprint.android.BuildConfig
import dev.stateprint.android.data.repository.RoomHistoryRepository
import dev.stateprint.android.data.repository.RoomRestoreRepository
import dev.stateprint.android.data.repository.RoomSnapshotRepository
import dev.stateprint.android.database.StateprintDatabase
import dev.stateprint.android.diff.DiffEngine
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.export.ArchiveValidator
import dev.stateprint.android.export.ExportManager
import dev.stateprint.android.export.ImportManager
import dev.stateprint.android.restore.RestoreExecutor
import dev.stateprint.android.restore.RestorePlanner
import dev.stateprint.android.security.KeystoreManager
import dev.stateprint.android.security.SnapshotCipher
import dev.stateprint.android.shizuku.ShizukuManager
import dev.stateprint.android.shizuku.ShizukuPrivilegedBackend
import dev.stateprint.android.snapshot.SnapshotManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

class NativeStateprintModule(reactContext: ReactApplicationContext) :
    NativeStateprintSpec(reactContext), LifecycleEventListener {

  companion object {
    const val NAME = "NativeStateprint"
    private const val REQ_EXPORT_DOC = 4101
    private const val REQ_IMPORT_DOC = 4102
    private const val PREFS_NAME = "stateprint_ui_prefs"
    private const val KEY_UI_PREFS = "ui_prefs_json"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val emitter = StateprintEventEmitter(reactContext)

  private val shizukuManager =
      ShizukuManager(
          context = reactContext.applicationContext,
          onStatusEvent = { emitter.emitShizukuStatus(it) },
          onServiceConnectedEvent = { emitter.emitServiceConnected() },
          onServiceDisconnectedEvent = { emitter.emitServiceDisconnected() },
      )
  private val privilegedBackend =
      ShizukuPrivilegedBackend(reactContext.applicationContext, shizukuManager)

  private val database by lazy { StateprintDatabase.getInstance(reactContext.applicationContext) }
  private val keystoreManager by lazy { KeystoreManager() }
  private val snapshotCipher by lazy { SnapshotCipher(keystoreManager) }
  private val snapshotRepository by lazy { RoomSnapshotRepository(database, snapshotCipher) }
  private val historyRepository by lazy { RoomHistoryRepository(database) }
  private val restoreRepository by lazy { RoomRestoreRepository(database) }

  private val snapshotManager by lazy {
    SnapshotManager(
        backend = privilegedBackend,
        snapshotRepository = snapshotRepository,
        historyRepository = historyRepository,
        appVersion = BuildConfig.VERSION_NAME,
        deviceProfileProvider = { currentDeviceProfile() },
    )
  }
  private val diffEngine by lazy { DiffEngine() }
  private val restorePlanner by lazy {
    RestorePlanner(privilegedBackend) { currentDeviceProfile() }
  }
  private val restoreExecutor by lazy {
    RestoreExecutor(
        backend = privilegedBackend,
        snapshotManager = snapshotManager,
        restoreRepository = restoreRepository,
        historyRepository = historyRepository,
    )
  }
  private val exportManager by lazy { ExportManager(snapshotRepository, historyRepository) }
  private val importManager by lazy {
    ImportManager(snapshotRepository, historyRepository, { currentDeviceProfile() })
  }

  private val activeJobs = ConcurrentHashMap<String, Job>()
  private var pendingPickerPromise: Promise? = null
  private var pendingPickerRequestCode: Int = 0

  private val activityEventListener: ActivityEventListener =
      object : BaseActivityEventListener() {
        override fun onActivityResult(
            activity: Activity,
            requestCode: Int,
            resultCode: Int,
            data: Intent?,
        ) {
          if (requestCode != REQ_EXPORT_DOC && requestCode != REQ_IMPORT_DOC) return
          val promise = pendingPickerPromise ?: return
          pendingPickerPromise = null
          if (resultCode != Activity.RESULT_OK || data?.data == null) {
            promise.reject(
                StateprintErrorCode.OPERATION_FAILED.name,
                "File selection was cancelled.",
            )
            return
          }
          promise.resolve(data.data.toString())
        }
      }

  init {
    NativeDiagnosticsLog.init(reactContext.applicationContext)
    reactContext.addLifecycleEventListener(this)
    reactContext.addActivityEventListener(activityEventListener)
  }

  override fun getName(): String = NAME

  override fun onHostResume() {
    shizukuManager.refreshStatus()
    scope.launch { shizukuManager.autoConnectIfGranted() }
  }

  override fun onHostPause() = Unit

  override fun onHostDestroy() {
    activeJobs.values.forEach { it.cancel() }
    activeJobs.clear()
    shizukuManager.destroy()
    scope.cancel()
  }

  private fun currentDeviceProfile(): DeviceProfile =
      DeviceProfile(
          manufacturer = Build.MANUFACTURER ?: "Unknown",
          model = Build.MODEL ?: "Unknown",
          deviceProduct = Build.PRODUCT ?: "Unknown",
          androidRelease = Build.VERSION.RELEASE ?: "Unknown",
          sdkLevel = Build.VERSION.SDK_INT,
          compatibilitySignature =
              "${Build.MANUFACTURER}:${Build.MODEL}:API${Build.VERSION.SDK_INT}",
      )

  private fun rejectMapped(promise: Promise, t: Throwable) {
    if (t is StateprintException) {
      NativeDiagnosticsLog.recordThrowable(
          source = "NativeBridge",
          code = t.code.name,
          t = t,
      )
      promise.reject(t.code.name, t.message, t)
    } else {
      NativeDiagnosticsLog.recordThrowable(
          source = "NativeBridge",
          code = StateprintErrorCode.OPERATION_FAILED.name,
          t = t,
      )
      promise.reject(
          StateprintErrorCode.OPERATION_FAILED.name,
          t.message ?: "Unexpected native error",
          t,
      )
    }
  }

  private fun runtimeStatusToJson(status: dev.stateprint.android.domain.model.ShizukuStatus): String {
    val dp = currentDeviceProfile()
    return JSONObject()
        .apply {
          put("schemaVersion", 1)
          put("appVersion", BuildConfig.VERSION_NAME)
          put("versionCode", BuildConfig.VERSION_CODE)
          put("applicationId", BuildConfig.APPLICATION_ID)
          put("deviceProfile", deviceProfileToJson(dp))
          put(
              "shizuku",
              JSONObject().apply {
                put("state", status.state.name)
                put("installed", status.installed)
                put("running", status.running)
                put("binderConnected", status.binderConnected)
                put("permissionGranted", status.permissionGranted)
                put("executionUid", status.executionUid)
                put("identity", status.identity.name)
                put("serverVersion", status.serverVersion)
                put("suiActive", status.suiActive)
                put("serviceReady", status.serviceReady)
                put("lastErrorCode", status.lastErrorCode?.name ?: JSONObject.NULL)
                put("lastErrorMessage", status.lastErrorMessage ?: JSONObject.NULL)
              },
          )
        }
        .toString()
  }

  private fun deviceProfileToJson(dp: DeviceProfile): JSONObject =
      JSONObject().apply {
        put("manufacturer", dp.manufacturer)
        put("model", dp.model)
        put("deviceProduct", dp.deviceProduct)
        put("androidRelease", dp.androidRelease)
        put("sdkLevel", dp.sdkLevel)
        put("compatibilitySignature", dp.compatibilitySignature)
      }

  private fun snapshotSummaryToJson(s: Snapshot): JSONObject {
    val covArr = JSONArray()
    s.categoryCoverage.forEach { cov ->
      covArr.put(
          JSONObject().apply {
            put("category", cov.category.name)
            put("captureStatus", cov.captureStatus.name)
            put("recordCount", cov.recordCount)
            put("categoryHash", cov.categoryHash)
            put("errorCode", cov.errorCode?.name ?: JSONObject.NULL)
            put("message", cov.message ?: JSONObject.NULL)
          }
      )
    }
    val tagsArr = JSONArray()
    s.tags.forEach { tagsArr.put(it) }
    return JSONObject().apply {
      put("id", s.id)
      put("name", s.name)
      put("description", s.description)
      put("createdAt", s.createdAt)
      put("parentSnapshotId", s.parentSnapshotId ?: JSONObject.NULL)
      put("parentStatus", s.parentStatus.name)
      put("schemaVersion", s.schemaVersion)
      put("applicationVersion", s.applicationVersion)
      put("complete", s.complete)
      put("snapshotHash", s.snapshotHash)
      put("tags", tagsArr)
      put("categoryCoverage", covArr)
      put("createdByRestoreSessionId", s.createdByRestoreSessionId ?: JSONObject.NULL)
      put("deviceSdkLevel", s.deviceProfile.sdkLevel)
      put("androidRelease", s.deviceProfile.androidRelease)
    }
  }

  private fun packageRecordToJson(
      pkg: dev.stateprint.android.domain.model.PackageRecord
  ): JSONObject {
    val permsArr = JSONArray()
    pkg.grantedDangerousPermissions.forEach { permsArr.put(it) }
    return JSONObject().apply {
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
      put("grantedDangerousPermissions", permsArr)
    }
  }

  private fun snapshotDetailToJson(s: Snapshot): JSONObject {
    val payload = s.payload
    val settingsArr = JSONArray()
    payload?.settings?.forEach { rec ->
      settingsArr.put(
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
    val pkgsArr = JSONArray()
    payload?.packages?.forEach { pkg -> pkgsArr.put(packageRecordToJson(pkg)) }
    val opsArr = JSONArray()
    payload?.appOps?.forEach { op ->
      opsArr.put(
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
    return JSONObject().apply {
      put("schemaVersion", 1)
      put("snapshot", snapshotSummaryToJson(s))
      put("deviceProfile", deviceProfileToJson(s.deviceProfile))
      put("settings", settingsArr)
      put("packages", pkgsArr)
      put("appOps", opsArr)
      put("decryptionError", s.decryptionError ?: JSONObject.NULL)
    }
  }

  private fun restoreSessionToJson(
      session: dev.stateprint.android.domain.model.RestoreSession
  ): JSONObject {
    val opsArr = JSONArray()
    session.operations.forEach { op ->
      opsArr.put(
          JSONObject().apply {
            put("operationId", op.operationId)
            put("settingKey", op.settingKey)
            put("label", op.label)
            put("previousValue", op.previousValue ?: JSONObject.NULL)
            put("targetValue", op.targetValue ?: JSONObject.NULL)
            put("finalValue", op.finalValue ?: JSONObject.NULL)
            put("privilegeUid", op.privilegeUid)
            put("executionResult", op.executionResult.name)
            put("verificationResult", op.verificationResult)
            put("compensationResult", op.compensationResult)
            put("errorCode", op.errorCode?.name ?: JSONObject.NULL)
            put("errorMessage", op.errorMessage ?: JSONObject.NULL)
            put("updatedAt", op.updatedAt)
          }
      )
    }
    return JSONObject().apply {
      put("schemaVersion", session.schemaVersion)
      put("sessionId", session.sessionId)
      put("targetSnapshotId", session.targetSnapshotId)
      put("safetySnapshotId", session.safetySnapshotId ?: JSONObject.NULL)
      put("status", session.status.name)
      put("startedAt", session.startedAt)
      put("completedAt", session.completedAt ?: JSONObject.NULL)
      put("operations", opsArr)
      put("summaryMessage", session.summaryMessage)
    }
  }

  override fun getRuntimeStatus(promise: Promise) {
    scope.launch {
      try {
        shizukuManager.autoConnectIfGranted()
        promise.resolve(runtimeStatusToJson(privilegedBackend.getShizukuStatus()))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun requestShizukuPermission(promise: Promise) {
    scope.launch {
      try {
        promise.resolve(runtimeStatusToJson(shizukuManager.requestPermission()))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun connectPrivilegedService(promise: Promise) {
    scope.launch {
      try {
        promise.resolve(runtimeStatusToJson(shizukuManager.connectUserService()))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun disconnectPrivilegedService(promise: Promise) {
    scope.launch {
      try {
        shizukuManager.disconnectUserService()
        promise.resolve(null)
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun getCapabilityReport(promise: Promise) {
    scope.launch {
      try {
        val report = privilegedBackend.getCapabilities()
        val arr = JSONArray()
        report.capabilities.forEach { cap ->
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
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", report.schemaVersion)
                  put("inspectedAt", report.inspectedAt)
                  put("executionUid", report.executionUid)
                  put("executionIdentity", report.executionIdentity.name)
                  put("capabilities", arr)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun inspectSystemSettings(categoryId: String, promise: Promise) {
    scope.launch {
      try {
        val list = privilegedBackend.inspectSystemSettings(categoryId)
        val arr = JSONArray()
        list.forEach { rec ->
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
        promise.resolve(JSONObject().apply { put("schemaVersion", 1); put("settings", arr) }.toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun inspectPackages(pageToken: String, pageSize: Double, promise: Promise) {
    scope.launch {
      try {
        val page =
            privilegedBackend.inspectPackages(
                pageToken.ifBlank { null },
                pageSize.toInt().coerceIn(1, 500),
            )
        val arr = JSONArray()
        page.packages.forEach { pkg -> arr.put(packageRecordToJson(pkg)) }
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", page.schemaVersion)
                  put("packages", arr)
                  put("nextCursor", page.nextCursor ?: JSONObject.NULL)
                  put("totalObserved", page.totalObserved)
                  put("complete", page.complete)
                  put("warning", page.warning ?: JSONObject.NULL)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun inspectAppOps(packageName: String, promise: Promise) {
    scope.launch {
      try {
        val records = privilegedBackend.inspectAppOps(packageName)
        val arr = JSONArray()
        records.forEach { rec ->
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
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", 1)
                  put("packageName", packageName)
                  put("records", arr)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun createSnapshot(requestJson: String, promise: Promise) {
    val opId =
        try {
          JSONObject(requestJson).optString("operationId", "cap-${System.currentTimeMillis()}")
        } catch (_: Throwable) {
          "cap-${System.currentTimeMillis()}"
        }
    val job =
        scope.launch {
          try {
            val req = JSONObject(requestJson)
            val name = req.getString("name")
            val desc = req.optString("description", "")
            val catArr = req.getJSONArray("categories")
            val cats =
                (0 until catArr.length())
                    .map { SnapshotCategory.valueOf(catArr.getString(it)) }
                    .toSet()
            val pkgsArr = req.optJSONArray("selectedAppOpsPackages") ?: JSONArray()
            val pkgs = (0 until pkgsArr.length()).map { pkgsArr.getString(it) }
            val tagsArr = req.optJSONArray("tags") ?: JSONArray()
            val tags = (0 until tagsArr.length()).map { tagsArr.getString(it) }

            val created =
                snapshotManager.createSnapshot(
                    name = name,
                    description = desc,
                    categories = cats,
                    selectedAppOpsPackages = pkgs,
                    tags = tags,
                ) { cat, status, completed, total, msg ->
                  emitter.emitCaptureProgress(opId, cat, status, completed, total, msg)
                }
            promise.resolve(snapshotDetailToJson(created).toString())
          } catch (ce: CancellationException) {
            promise.reject(StateprintErrorCode.OPERATION_FAILED.name, "Snapshot capture cancelled.", ce)
          } catch (t: Throwable) {
            rejectMapped(promise, t)
          } finally {
            activeJobs.remove(opId)
          }
        }
    activeJobs[opId] = job
  }

  override fun getSnapshot(snapshotId: String, promise: Promise) {
    scope.launch {
      try {
        val snap = snapshotManager.getSnapshot(snapshotId)
        promise.resolve(snapshotDetailToJson(snap).toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun listSnapshots(page: Double, pageSize: Double, promise: Promise) {
    scope.launch {
      try {
        val (items, total, incomplete) =
            snapshotManager.listSnapshots(page.toInt(), pageSize.toInt())
        val arr = JSONArray()
        items.forEach { arr.put(snapshotSummaryToJson(it)) }
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", 1)
                  put("items", arr)
                  put("totalCount", total)
                  put("incompleteCount", incomplete)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun renameSnapshot(snapshotId: String, newName: String, promise: Promise) {
    scope.launch {
      try {
        val updated = snapshotManager.renameSnapshot(snapshotId, newName)
        promise.resolve(snapshotSummaryToJson(updated).toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun tagSnapshot(snapshotId: String, tag: String, promise: Promise) {
    scope.launch {
      try {
        val updated = snapshotManager.addTag(snapshotId, tag)
        promise.resolve(snapshotSummaryToJson(updated).toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun removeSnapshotTag(snapshotId: String, tag: String, promise: Promise) {
    scope.launch {
      try {
        val updated = snapshotManager.removeTag(snapshotId, tag)
        promise.resolve(snapshotSummaryToJson(updated).toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun deleteSnapshot(snapshotId: String, promise: Promise) {
    scope.launch {
      try {
        val deleted = snapshotManager.deleteSnapshot(snapshotId)
        promise.resolve(JSONObject().apply { put("deleted", deleted) }.toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun getActivityHistory(limit: Double, promise: Promise) {
    scope.launch {
      try {
        val items = historyRepository.listActivities(limit.toInt().coerceIn(1, 500))
        val arr = JSONArray()
        items.forEach { act ->
          arr.put(
              JSONObject().apply {
                put("id", act.id)
                put("timestamp", act.timestamp)
                put("type", act.type.name)
                put("title", act.title)
                put("status", act.status)
                put("relatedSnapshotId", act.relatedSnapshotId ?: JSONObject.NULL)
                put("relatedSessionId", act.relatedSessionId ?: JSONObject.NULL)
                put("details", act.details)
              }
          )
        }
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", 1)
                  put("items", arr)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  private fun comparisonReportToJson(
      report: dev.stateprint.android.domain.model.ComparisonReport
  ): String {
    val arr = JSONArray()
    report.entries.forEach { e ->
      arr.put(
          JSONObject().apply {
            put("id", e.id)
            put("category", e.category.name)
            put("recordIdentifier", e.recordIdentifier)
            put("label", e.label)
            put("changeType", e.changeType.name)
            put("previousValue", e.previousValue ?: JSONObject.NULL)
            put("currentValue", e.currentValue ?: JSONObject.NULL)
            put("restorable", e.restorable)
            put("warning", e.warning ?: JSONObject.NULL)
            put("reason", e.reason ?: JSONObject.NULL)
          }
      )
    }
    return JSONObject()
        .apply {
          put("schemaVersion", report.schemaVersion)
          put("snapshotAId", report.snapshotAId)
          put("snapshotBId", report.snapshotBId)
          put("snapshotAName", report.snapshotAName)
          put("snapshotBName", report.snapshotBName)
          put("identical", report.identical)
          put(
              "summary",
              JSONObject().apply {
                put("added", report.summary.added)
                put("removed", report.summary.removed)
                put("modified", report.summary.modified)
                put("unchanged", report.summary.unchanged)
                put("unsupported", report.summary.unsupported)
                put("unknown", report.summary.unknown)
                put("notCaptured", report.summary.notCaptured)
              },
          )
          put("entries", arr)
        }
        .toString()
  }

  private fun restorePlanToJson(plan: dev.stateprint.android.domain.model.RestorePlan): String {
    val arr = JSONArray()
    plan.entries.forEach { e ->
      arr.put(
          JSONObject().apply {
            put("operationId", e.operationId)
            put("settingId", e.settingId)
            put("label", e.label)
            put("namespace", e.namespace.androidName)
            put("key", e.key)
            put("currentValue", e.currentValue ?: JSONObject.NULL)
            put("targetValue", e.targetValue ?: JSONObject.NULL)
            put("eligible", e.eligible)
            put("selectedByDefault", e.selectedByDefault)
            put("conflictDetected", e.conflictDetected)
            put("reason", e.reason)
            put("warning", e.warning ?: JSONObject.NULL)
          }
      )
    }
    return JSONObject()
        .apply {
          put("schemaVersion", plan.schemaVersion)
          put("planId", plan.planId)
          put("confirmationToken", plan.confirmationToken)
          put("targetSnapshotId", plan.targetSnapshotId)
          put("targetSnapshotName", plan.targetSnapshotName)
          put("compatibleDevice", plan.compatibleDevice)
          put("compatibilityMessage", plan.compatibilityMessage)
          put("safetySnapshotRequired", plan.safetySnapshotRequired)
          put("entries", arr)
        }
        .toString()
  }

  private suspend fun collectTransientLiveSnapshot(
      categories: Set<SnapshotCategory>,
      appOpsPackages: List<String>,
  ): Snapshot {
    val collector = dev.stateprint.android.snapshot.SnapshotCollector(privilegedBackend)
    val collected = collector.collect(categories, appOpsPackages)
    return Snapshot(
        id = "LIVE_DEVICE",
        name = "Live Device (${Build.MODEL ?: "Current"})",
        description = "Transient current-device observation",
        createdAt = System.currentTimeMillis(),
        parentSnapshotId = null,
        parentStatus = dev.stateprint.android.domain.model.ParentLineageStatus.ROOT,
        deviceProfile = currentDeviceProfile(),
        schemaVersion = 1,
        applicationVersion = BuildConfig.VERSION_NAME,
        complete = collected.complete,
        snapshotHash = "live",
        categoryCoverage = collected.coverage,
        tags = emptyList(),
        payload = collected.payload,
    )
  }

  override fun compareSnapshots(snapshotAId: String, snapshotBId: String, promise: Promise) {
    scope.launch {
      try {
        val a = snapshotManager.getSnapshot(snapshotAId)
        val b = snapshotManager.getSnapshot(snapshotBId)
        promise.resolve(comparisonReportToJson(diffEngine.compare(a, b)))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun compareSnapshotWithLive(snapshotId: String, promise: Promise) {
    scope.launch {
      try {
        val baseline = snapshotManager.getSnapshot(snapshotId)
        val selectedCats =
            baseline.categoryCoverage
                .filter { it.captureStatus != dev.stateprint.android.domain.model.CaptureStatus.NOT_SELECTED }
                .map { it.category }
                .toSet()
                .ifEmpty { setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES) }
        val appOpsPkgs = baseline.payload?.appOps?.map { it.packageName }?.distinct() ?: emptyList()
        val live = collectTransientLiveSnapshot(selectedCats, appOpsPkgs)
        promise.resolve(comparisonReportToJson(diffEngine.compare(baseline, live)))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun exportMarkdownDiff(snapshotAId: String, snapshotBId: String, promise: Promise) {
    scope.launch {
      try {
        val a = snapshotManager.getSnapshot(snapshotAId)
        val b =
            if (snapshotBId == "LIVE_DEVICE") {
              val selectedCats =
                  a.categoryCoverage
                      .filter { it.captureStatus != dev.stateprint.android.domain.model.CaptureStatus.NOT_SELECTED }
                      .map { it.category }
                      .toSet()
                      .ifEmpty { setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES) }
              val appOpsPkgs = a.payload?.appOps?.map { it.packageName }?.distinct() ?: emptyList()
              collectTransientLiveSnapshot(selectedCats, appOpsPkgs)
            } else {
              snapshotManager.getSnapshot(snapshotBId)
            }
        promise.resolve(diffEngine.formatMarkdownChangelog(diffEngine.compare(a, b)))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun buildRestorePlan(snapshotId: String, selectionJson: String, promise: Promise) {
    scope.launch {
      try {
        val snap = snapshotManager.getSnapshot(snapshotId)
        val selObj = JSONObject(selectionJson)
        val selArr = selObj.optJSONArray("selectedOperationIds") ?: JSONArray()
        val selectedIds = (0 until selArr.length()).map { selArr.getString(it) }.toSet()
        promise.resolve(restorePlanToJson(restorePlanner.buildPlan(snap, selectedIds)))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun buildPresetRestorePlan(presetId: String, promise: Promise) {
    scope.launch {
      try {
        promise.resolve(restorePlanToJson(restorePlanner.buildPresetPlan(presetId)))
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun executeRestore(planId: String, confirmationToken: String, promise: Promise) {
    val job =
        scope.launch {
          try {
            val plan = restorePlanner.consumeVerifiedPlan(planId, confirmationToken)
            val session =
                restoreExecutor.execute(
                    plan = plan,
                    onOperationCompleted = { op ->
                      emitter.emitRestoreOperationCompleted(
                          planId,
                          op.operationId,
                          op.executionResult.name,
                      )
                    },
                ) { sId, opId, key, status, done, total, msg ->
                  emitter.emitRestoreProgress(sId, opId, key, status, done, total, msg)
                }
            if (session.status ==
                dev.stateprint.android.domain.model.RestoreSessionStatus.RECOVERY_REQUIRED
            ) {
              emitter.emitRestoreInterrupted(session.sessionId, session.summaryMessage)
            }
            promise.resolve(restoreSessionToJson(session).toString())
          } catch (t: Throwable) {
            rejectMapped(promise, t)
          } finally {
            activeJobs.remove(planId)
          }
        }
    activeJobs[planId] = job
  }

  override fun getRestoreReport(sessionId: String, promise: Promise) {
    scope.launch {
      try {
        val session =
            restoreRepository.getSession(sessionId)
                ?: throw StateprintException(
                    StateprintErrorCode.DATABASE_ERROR,
                    "Restore session '$sessionId' not found.",
                )
        promise.resolve(restoreSessionToJson(session).toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun getInterruptedRestoreSessions(promise: Promise) {
    scope.launch {
      try {
        val sessions = restoreRepository.getInterruptedSessions()
        val arr = JSONArray()
        sessions.forEach { arr.put(restoreSessionToJson(it)) }
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", 1)
                  put("sessions", arr)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun cancelOperation(operationId: String, promise: Promise) {
    val job = activeJobs.remove(operationId)
    if (job != null) {
      job.cancel()
      promise.resolve(true)
    } else {
      promise.resolve(false)
    }
  }

  override fun pickExportDestination(suggestedFileName: String, promise: Promise) {
    val activity = reactApplicationContext.currentActivity
    if (activity == null) {
      promise.reject(StateprintErrorCode.OPERATION_FAILED.name, "No foreground Activity available.")
      return
    }
    pendingPickerPromise?.reject(
        StateprintErrorCode.OPERATION_FAILED.name,
        "Superseded by a new file picker request.",
    )
    pendingPickerPromise = promise
    pendingPickerRequestCode = REQ_EXPORT_DOC
    val intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
          addCategory(Intent.CATEGORY_OPENABLE)
          type = "application/octet-stream"
          putExtra(Intent.EXTRA_TITLE, suggestedFileName)
        }
    activity.startActivityForResult(intent, REQ_EXPORT_DOC)
  }

  override fun exportSnapshot(
      snapshotId: String,
      destinationUri: String,
      password: String,
      promise: Promise,
  ) {
    scope.launch {
      try {
        val uri = Uri.parse(destinationUri)
        val out =
            reactApplicationContext.contentResolver.openOutputStream(uri)
                ?: throw StateprintException(
                    StateprintErrorCode.OPERATION_FAILED,
                    "Unable to open export destination URI.",
                )
        val fileName = uri.lastPathSegment ?: "snapshot.spexport"
        val res = exportManager.exportToStream(snapshotId, password, fileName, out)
        promise.resolve(
            JSONObject()
                .apply {
                  put("exportedBytes", res.exportedBytes)
                  put("fileName", res.fileName)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun pickImportArchive(promise: Promise) {
    val activity = reactApplicationContext.currentActivity
    if (activity == null) {
      promise.reject(StateprintErrorCode.OPERATION_FAILED.name, "No foreground Activity available.")
      return
    }
    pendingPickerPromise?.reject(
        StateprintErrorCode.OPERATION_FAILED.name,
        "Superseded by a new file picker request.",
    )
    pendingPickerPromise = promise
    pendingPickerRequestCode = REQ_IMPORT_DOC
    val intent =
        Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
          addCategory(Intent.CATEGORY_OPENABLE)
          type = "*/*"
        }
    activity.startActivityForResult(intent, REQ_IMPORT_DOC)
  }

  override fun validateImport(uri: String, promise: Promise) {
    scope.launch {
      try {
        val bytes =
            reactApplicationContext.contentResolver.openInputStream(Uri.parse(uri))?.use {
              ArchiveValidator.readBoundedStream(it)
            }
                ?: throw StateprintException(
                    StateprintErrorCode.IMPORT_INVALID,
                    "Unable to open selected import URI.",
                )
        val summary = importManager.validateArchive(bytes)
        val cats = JSONArray()
        summary.categories.forEach { cats.put(it.name) }
        val warns = JSONArray()
        summary.warnings.forEach { warns.put(it) }
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", 1)
                  put("valid", summary.valid)
                  put("archiveFormatVersion", summary.archiveFormatVersion)
                  put("snapshotId", summary.snapshotId ?: JSONObject.NULL)
                  put("snapshotName", summary.snapshotName ?: JSONObject.NULL)
                  put("sourceDeviceLabel", summary.sourceDeviceLabel ?: JSONObject.NULL)
                  put("categories", cats)
                  put("duplicateSnapshotExists", summary.duplicateSnapshotExists)
                  put("deviceCompatible", summary.deviceCompatible)
                  put("warnings", warns)
                  put("errorMessage", summary.errorMessage ?: JSONObject.NULL)
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun importSnapshot(uri: String, password: String, promise: Promise) {
    scope.launch {
      try {
        val bytes =
            reactApplicationContext.contentResolver.openInputStream(Uri.parse(uri))?.use {
              ArchiveValidator.readBoundedStream(it)
            }
                ?: throw StateprintException(
                    StateprintErrorCode.IMPORT_INVALID,
                    "Unable to open selected import URI.",
                )
        val saved = importManager.importArchive(bytes, password)
        promise.resolve(snapshotSummaryToJson(saved).toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun getUiPreferences(promise: Promise) {
    try {
      val prefs =
          reactApplicationContext.getSharedPreferences(
              PREFS_NAME,
              android.content.Context.MODE_PRIVATE,
          )
      val saved = prefs.getString(KEY_UI_PREFS, null)
      if (saved != null) {
        promise.resolve(saved)
      } else {
        promise.resolve(
            JSONObject()
                .apply {
                  put("themeMode", "system")
                  put("onboardingCompleted", false)
                  put("biometricLockEnabled", false)
                  put("defaultCategories", JSONArray(listOf("SYSTEM_SETTINGS", "PACKAGES")))
                }
                .toString()
        )
      }
    } catch (t: Throwable) {
      rejectMapped(promise, t)
    }
  }

  override fun setUiPreferences(prefsJson: String, promise: Promise) {
    try {
      val obj = JSONObject(prefsJson)
      reactApplicationContext
          .getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
          .edit()
          .putString(KEY_UI_PREFS, obj.toString())
          .apply()
      promise.resolve(null)
    } catch (t: Throwable) {
      rejectMapped(promise, t)
    }
  }

  override fun getExtendedTelemetry(promise: Promise) {
    scope.launch {
      try {
        val roles = privilegedBackend.collectDeviceRolesSummary()
        val patch =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH
            else "Unknown"
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", 1)
                  put("buildFingerprint", Build.FINGERPRINT ?: "Unknown")
                  put("securityPatch", patch)
                  put("androidRelease", Build.VERSION.RELEASE ?: "Unknown")
                  put("sdkLevel", Build.VERSION.SDK_INT)
                  put("defaultLauncher", roles["defaultLauncher"] ?: "Unknown")
                  put("defaultBrowser", roles["defaultBrowser"] ?: "Unknown")
                  put("enabledInputMethods", roles["enabledInputMethods"] ?: "None")
                  put(
                      "enabledAccessibilityServices",
                      roles["enabledAccessibilityServices"] ?: "None",
                  )
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun pruneSafetySnapshots(keepLatestCount: Double, promise: Promise) {
    scope.launch {
      try {
        val pruned = snapshotManager.pruneSafetySnapshots(keepLatestCount.toInt())
        promise.resolve(JSONObject().apply { put("prunedCount", pruned) }.toString())
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun authenticateBiometric(reason: String, promise: Promise) {
    val activity = reactApplicationContext.currentActivity as? FragmentActivity
    if (activity == null) {
      promise.reject(
          StateprintErrorCode.OPERATION_FAILED.name,
          "No foreground FragmentActivity available for biometric authentication.",
      )
      return
    }
    val mgr = BiometricManager.from(activity)
    val authenticators =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          BiometricManager.Authenticators.BIOMETRIC_STRONG or
              BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
          BiometricManager.Authenticators.BIOMETRIC_WEAK or
              BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    val canAuth = mgr.canAuthenticate(authenticators)
    if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
      promise.reject(
          StateprintErrorCode.CAPABILITY_UNAVAILABLE.name,
          "No device biometric or screen lock credential is enrolled (code $canAuth).",
      )
      return
    }
    activity.runOnUiThread {
      try {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback =
            object : BiometricPrompt.AuthenticationCallback() {
              override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                promise.resolve(true)
              }

              override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                promise.reject(
                    StateprintErrorCode.OPERATION_FAILED.name,
                    "Authentication cancelled or failed: $errString",
                )
              }
            }
        val prompt = BiometricPrompt(activity, executor, callback)
        val info =
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Stateprint")
                .setSubtitle(reason.ifBlank { "Authenticate to access snapshots and restores" })
                .setAllowedAuthenticators(authenticators)
                .build()
        prompt.authenticate(info)
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun getDiagnosticsReport(promise: Promise) {
    scope.launch {
      try {
        val count = database.snapshotDao().countSnapshots()
        val interrupted = restoreRepository.getInterruptedSessions().size
        promise.resolve(
            JSONObject()
                .apply {
                  put("schemaVersion", 1)
                  put("appVersion", BuildConfig.VERSION_NAME)
                  put("sdkLevel", Build.VERSION.SDK_INT)
                  put("processUid", android.os.Process.myUid())
                  put("keystoreAvailable", keystoreManager.isKeyStoreAvailable())
                  put("databaseSchemaVersion", StateprintDatabase.SCHEMA_VERSION)
                  put("snapshotCount", count)
                  put("interruptedRestoreCount", interrupted)
                  put("nativeEvents", NativeDiagnosticsLog.snapshotJsonArray())
                }
                .toString()
        )
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun clearAllLocalData(promise: Promise) {
    scope.launch {
      try {
        database.clearAllTables()
        reactApplicationContext
            .getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        promise.resolve(true)
      } catch (t: Throwable) {
        rejectMapped(promise, t)
      }
    }
  }

  override fun addListener(eventName: String) = Unit

  override fun removeListeners(count: Double) = Unit
}
