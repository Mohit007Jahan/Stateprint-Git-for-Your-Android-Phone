package dev.stateprint.android.bridge

import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.modules.core.DeviceEventManagerModule
import dev.stateprint.android.domain.model.ShizukuStatus
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.RestoreSessionStatus
import org.json.JSONObject

class StateprintEventEmitter(private val reactContext: ReactApplicationContext) {
  @Volatile private var lastProgressEmitAt = 0L

  private fun emit(eventName: String, payload: String) {
    if (!reactContext.hasActiveReactInstance()) return
    reactContext
        .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
        .emit(eventName, payload)
  }

  fun emitShizukuStatus(status: ShizukuStatus) {
    val json =
        JSONObject()
            .apply {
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
            }
            .toString()
    emit("ShizukuStatusChanged", json)
  }

  fun emitServiceConnected() {
    emit("PrivilegedServiceConnected", "{}")
  }

  fun emitServiceDisconnected() {
    emit("PrivilegedServiceDisconnected", "{}")
  }

  fun emitCaptureProgress(
      operationId: String,
      category: SnapshotCategory,
      status: String,
      completedSteps: Int,
      totalSteps: Int,
      message: String,
      force: Boolean = false,
  ) {
    val now = System.currentTimeMillis()
    if (!force && now - lastProgressEmitAt < 80L) return
    lastProgressEmitAt = now
    emit(
        "CaptureProgress",
        JSONObject()
            .apply {
              put("operationId", operationId)
              put("category", category.name)
              put("status", status)
              put("completedSteps", completedSteps)
              put("totalSteps", totalSteps)
              put("message", message)
            }
            .toString(),
    )
  }

  fun emitRestoreProgress(
      sessionId: String,
      operationId: String,
      settingKey: String,
      status: RestoreSessionStatus,
      completedCount: Int,
      totalCount: Int,
      message: String,
  ) {
    emit(
        "RestoreProgress",
        JSONObject()
            .apply {
              put("sessionId", sessionId)
              put("operationId", operationId)
              put("settingKey", settingKey)
              put("status", status.name)
              put("completedCount", completedCount)
              put("totalCount", totalCount)
              put("message", message)
            }
            .toString(),
    )
  }

  fun emitRestoreOperationCompleted(sessionId: String, operationId: String, status: String) {
    emit(
        "RestoreOperationCompleted",
        JSONObject()
            .apply {
              put("sessionId", sessionId)
              put("operationId", operationId)
              put("status", status)
            }
            .toString(),
    )
  }

  fun emitRestoreInterrupted(sessionId: String, message: String) {
    emit(
        "RestoreInterrupted",
        JSONObject()
            .apply {
              put("sessionId", sessionId)
              put("message", message)
            }
            .toString(),
    )
  }
}
