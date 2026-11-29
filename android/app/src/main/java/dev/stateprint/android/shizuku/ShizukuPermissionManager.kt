package dev.stateprint.android.shizuku

import android.content.pm.PackageManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicInteger

class ShizukuPermissionManager {
  private val nextRequestCode = AtomicInteger(1001)
  private var activeListener: Shizuku.OnRequestPermissionResultListener? = null

  fun isGranted(): Boolean {
    return try {
      if (!Shizuku.pingBinder() || Shizuku.isPreV11()) return false
      Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) {
      false
    }
  }

  suspend fun requestPermission(timeoutMs: Long = 30_000L): Boolean {
    if (isGranted()) return true
    val code = nextRequestCode.getAndIncrement()
    val deferred = CompletableDeferred<Boolean>()
    val listener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
          if (requestCode == code && !deferred.isCompleted) {
            deferred.complete(grantResult == PackageManager.PERMISSION_GRANTED)
          }
        }
    activeListener?.let { Shizuku.removeRequestPermissionResultListener(it) }
    activeListener = listener
    Shizuku.addRequestPermissionResultListener(listener)
    return try {
      Shizuku.requestPermission(code)
      withTimeoutOrNull(timeoutMs) { deferred.await() } ?: false
    } finally {
      Shizuku.removeRequestPermissionResultListener(listener)
      if (activeListener === listener) {
        activeListener = null
      }
    }
  }

  fun cleanup() {
    activeListener?.let { Shizuku.removeRequestPermissionResultListener(it) }
    activeListener = null
  }
}
