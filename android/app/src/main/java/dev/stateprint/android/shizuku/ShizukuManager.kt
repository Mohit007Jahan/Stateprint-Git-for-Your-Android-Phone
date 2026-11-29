package dev.stateprint.android.shizuku

import android.content.Context
import android.os.Process
import dev.stateprint.android.domain.model.ExecutionIdentity
import dev.stateprint.android.domain.model.ShizukuConnectionState
import dev.stateprint.android.domain.model.ShizukuStatus
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.privileged.IStateprintUserService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

class ShizukuManager(
    context: Context,
    private val onStatusEvent: (ShizukuStatus) -> Unit = {},
    private val onServiceConnectedEvent: () -> Unit = {},
    private val onServiceDisconnectedEvent: () -> Unit = {},
) {
  private val binderManager = ShizukuBinderManager(context)
  private val permissionManager = ShizukuPermissionManager()
  private val serviceConnector = UserServiceConnector(context)

  private val _status = MutableStateFlow(computeStatus(ShizukuConnectionState.NOT_CHECKED))
  val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

  @Volatile private var permissionDeniedExplicitly = false
  @Volatile private var requestingPermission = false
  @Volatile private var startingService = false
  @Volatile private var userDisconnectedManually = false
  @Volatile private var lastErrorCode: StateprintErrorCode? = null
  @Volatile private var lastErrorMessage: String? = null

  init {
    serviceConnector.setOnDisconnectedListener {
      refreshAndEmit(ShizukuConnectionState.SERVICE_DISCONNECTED)
      onServiceDisconnectedEvent()
    }
    binderManager.registerListeners(
        onReceived = {
          permissionDeniedExplicitly = false
          refreshAndEmit()
        },
        onDead = {
          serviceConnector.unbind()
          lastErrorCode = StateprintErrorCode.SHIZUKU_BINDER_DEAD
          lastErrorMessage = "Shizuku Binder connection was lost"
          refreshAndEmit(ShizukuConnectionState.BINDER_UNAVAILABLE)
          onServiceDisconnectedEvent()
        },
    )
  }

  fun refreshStatus(): ShizukuStatus {
    val updated = computeStatus()
    _status.value = updated
    return updated
  }

  private fun refreshAndEmit(overrideState: ShizukuConnectionState? = null): ShizukuStatus {
    val updated = computeStatus(overrideState)
    _status.value = updated
    onStatusEvent(updated)
    return updated
  }

  private fun computeStatus(overrideState: ShizukuConnectionState? = null): ShizukuStatus {
    val installed = binderManager.isShizukuInstalled()
    val binderAlive = binderManager.isBinderAlive()
    val unsupported = binderAlive && binderManager.isUnsupportedVersion()
    val permGranted = binderAlive && !unsupported && permissionManager.isGranted()
    val serverUid = if (binderAlive) binderManager.getServerUid() else Process.myUid()
    val identity =
        if (binderAlive && permGranted) PrivilegeInspector.classifyUid(serverUid)
        else ExecutionIdentity.NORMAL_APP
    val svc = serviceConnector.getServiceOrNull()
    val serviceReady = binderAlive && permGranted && svc != null

    val state =
        overrideState
            ?: when {
              !installed -> ShizukuConnectionState.SHIZUKU_NOT_INSTALLED
              !binderAlive -> ShizukuConnectionState.SHIZUKU_STOPPED
              unsupported -> ShizukuConnectionState.UNSUPPORTED_VERSION
              requestingPermission -> ShizukuConnectionState.PERMISSION_REQUESTING
              !permGranted && permissionDeniedExplicitly -> ShizukuConnectionState.PERMISSION_DENIED
              !permGranted -> ShizukuConnectionState.PERMISSION_REQUIRED
              startingService -> ShizukuConnectionState.SERVICE_STARTING
              serviceReady -> ShizukuConnectionState.SERVICE_READY
              identity == ExecutionIdentity.ROOT -> ShizukuConnectionState.CONNECTED_ROOT
              else -> ShizukuConnectionState.CONNECTED_SHELL
            }

    return ShizukuStatus(
        state = state,
        installed = installed,
        running = binderAlive,
        binderConnected = binderAlive,
        permissionGranted = permGranted,
        executionUid = if (serviceReady || (binderAlive && permGranted)) serverUid else Process.myUid(),
        identity = identity,
        serverVersion = binderManager.getServerVersion(),
        suiActive = binderManager.isSuiActive(),
        serviceReady = serviceReady,
        lastErrorCode = lastErrorCode,
        lastErrorMessage = lastErrorMessage,
    )
  }

  suspend fun requestPermission(): ShizukuStatus {
    lastErrorCode = null
    lastErrorMessage = null
    if (!binderManager.isShizukuInstalled()) {
      throw StateprintException(
          StateprintErrorCode.SHIZUKU_NOT_INSTALLED,
          "Shizuku is not installed on this device.",
      )
    }
    if (!binderManager.isBinderAlive()) {
      throw StateprintException(
          StateprintErrorCode.SHIZUKU_NOT_RUNNING,
          "Shizuku is installed but not running.",
      )
    }
    if (binderManager.isUnsupportedVersion()) {
      throw StateprintException(
          StateprintErrorCode.UNSUPPORTED_ANDROID_VERSION,
          "Shizuku server version is below v11 and unsupported.",
      )
    }
    requestingPermission = true
    refreshAndEmit()
    return try {
      val granted = permissionManager.requestPermission()
      permissionDeniedExplicitly = !granted
      if (!granted) {
        lastErrorCode = StateprintErrorCode.SHIZUKU_PERMISSION_DENIED
        lastErrorMessage = "Shizuku permission request was denied or timed out."
        refreshAndEmit()
        throw StateprintException(
            StateprintErrorCode.SHIZUKU_PERMISSION_DENIED,
            lastErrorMessage!!,
        )
      }
      refreshAndEmit()
    } finally {
      requestingPermission = false
    }
  }

  suspend fun connectUserService(): ShizukuStatus {
    userDisconnectedManually = false
    lastErrorCode = null
    lastErrorMessage = null
    if (!binderManager.isShizukuInstalled()) {
      throw StateprintException(StateprintErrorCode.SHIZUKU_NOT_INSTALLED, "Shizuku is not installed.")
    }
    if (!binderManager.isBinderAlive()) {
      throw StateprintException(StateprintErrorCode.SHIZUKU_NOT_RUNNING, "Shizuku is not running.")
    }
    if (!permissionManager.isGranted()) {
      throw StateprintException(
          StateprintErrorCode.SHIZUKU_PERMISSION_DENIED,
          "Grant Shizuku permission before connecting UserService.",
      )
    }
    startingService = true
    refreshAndEmit()
    try {
      val svc = serviceConnector.bindAndVerify()
      if (svc == null) {
        lastErrorCode = StateprintErrorCode.USER_SERVICE_UNAVAILABLE
        lastErrorMessage = "Failed to bind Stateprint privileged UserService."
        refreshAndEmit(ShizukuConnectionState.ERROR)
        throw StateprintException(
            StateprintErrorCode.USER_SERVICE_UNAVAILABLE,
            lastErrorMessage!!,
        )
      }
      // Harmless health check verifying actual UID inside UserService
      val infoJson = JSONObject(svc.getRuntimeInfo())
      val remoteUid = infoJson.optInt("uid", -1)
      if (remoteUid < 0) {
        throw StateprintException(
            StateprintErrorCode.USER_SERVICE_UNAVAILABLE,
            "UserService health check returned invalid UID.",
        )
      }
      val status = refreshAndEmit()
      onServiceConnectedEvent()
      return status
    } finally {
      startingService = false
    }
  }

  suspend fun autoConnectIfGranted(): Boolean {
    if (userDisconnectedManually || startingService) return false
    if (!binderManager.isShizukuInstalled() ||
        !binderManager.isBinderAlive() ||
        binderManager.isUnsupportedVersion() ||
        !permissionManager.isGranted()) {
      return false
    }
    if (getConnectedServiceOrNull() != null) return true
    return try {
      connectUserService()
      true
    } catch (_: Throwable) {
      false
    }
  }

  fun disconnectUserService(): ShizukuStatus {
    userDisconnectedManually = true
    serviceConnector.unbind()
    val status = refreshAndEmit()
    onServiceDisconnectedEvent()
    return status
  }

  fun getConnectedServiceOrNull(): IStateprintUserService? =
      if (binderManager.isBinderAlive() && permissionManager.isGranted()) {
        serviceConnector.getServiceOrNull()
      } else {
        null
      }

  fun destroy() {
    serviceConnector.unbind()
    permissionManager.cleanup()
    binderManager.unregisterListeners()
  }
}
