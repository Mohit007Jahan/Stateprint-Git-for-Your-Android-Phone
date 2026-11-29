package dev.stateprint.android.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import dev.stateprint.android.BuildConfig
import dev.stateprint.android.privileged.IStateprintUserService
import dev.stateprint.android.privileged.StateprintUserService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

class UserServiceConnector(private val context: Context) {
  @Volatile private var service: IStateprintUserService? = null
  @Volatile private var bound = false
  private var pendingDeferred: CompletableDeferred<IStateprintUserService?>? = null

  private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
    Shizuku.UserServiceArgs(ComponentName(context, StateprintUserService::class.java))
        .daemon(false)
        .processNameSuffix("privileged")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)
  }

  private var onDisconnectedCallback: (() -> Unit)? = null

  private val connection =
      object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
          val resolved = if (binder != null) IStateprintUserService.Stub.asInterface(binder) else null
          service = resolved
          bound = resolved != null
          val deferred = pendingDeferred
          pendingDeferred = null
          if (deferred != null && !deferred.isCompleted) {
            deferred.complete(resolved)
          }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
          service = null
          bound = false
          val deferred = pendingDeferred
          pendingDeferred = null
          if (deferred != null && !deferred.isCompleted) {
            deferred.complete(null)
          }
          onDisconnectedCallback?.invoke()
        }
      }

  fun setOnDisconnectedListener(callback: () -> Unit) {
    onDisconnectedCallback = callback
  }

  fun getServiceOrNull(): IStateprintUserService? {
    val current = service
    return if (current != null && current.asBinder().isBinderAlive) current else null
  }

  suspend fun bindAndVerify(timeoutMs: Long = 10_000L): IStateprintUserService? {
    val existing = getServiceOrNull()
    if (existing != null) return existing

    val deferred = CompletableDeferred<IStateprintUserService?>()
    pendingDeferred = deferred
    try {
      Shizuku.bindUserService(userServiceArgs, connection)
    } catch (_: Throwable) {
      pendingDeferred = null
      return null
    }

    return try {
      withTimeoutOrNull(timeoutMs) { deferred.await() }
    } finally {
      if (pendingDeferred === deferred) {
        pendingDeferred = null
      }
    }
  }

  fun unbind() {
    val current = service
    service = null
    bound = false
    try {
      current?.destroy()
    } catch (_: Throwable) {
      // Remote process may already have exited.
    }
    try {
      Shizuku.unbindUserService(userServiceArgs, connection, true)
    } catch (_: Throwable) {
      // Ignore if already unbound or binder dead.
    }
  }
}
