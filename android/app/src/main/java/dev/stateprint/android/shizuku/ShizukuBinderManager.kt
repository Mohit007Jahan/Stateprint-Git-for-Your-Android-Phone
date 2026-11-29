package dev.stateprint.android.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import rikka.shizuku.Shizuku
import rikka.sui.Sui

class ShizukuBinderManager(private val context: Context) {
  companion object {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val MIN_SUPPORTED_SHIZUKU_VERSION = 11
  }

  private var receivedListener: Shizuku.OnBinderReceivedListener? = null
  private var deadListener: Shizuku.OnBinderDeadListener? = null

  fun isShizukuInstalled(): Boolean {
    return try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
            SHIZUKU_PACKAGE,
            PackageManager.PackageInfoFlags.of(0L),
        )
      } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
      }
      true
    } catch (_: Throwable) {
      Sui.isSui()
    }
  }

  fun isBinderAlive(): Boolean =
      try {
        Shizuku.pingBinder()
      } catch (_: Throwable) {
        false
      }

  fun isSuiActive(): Boolean =
      try {
        Sui.isSui()
      } catch (_: Throwable) {
        false
      }

  fun getServerVersion(): Int =
      try {
        if (isBinderAlive()) Shizuku.getVersion() else -1
      } catch (_: Throwable) {
        -1
      }

  fun isUnsupportedVersion(): Boolean {
    if (!isBinderAlive()) return false
    return try {
      Shizuku.isPreV11() || Shizuku.getVersion() < MIN_SUPPORTED_SHIZUKU_VERSION
    } catch (_: Throwable) {
      true
    }
  }

  fun getServerUid(): Int =
      try {
        if (isBinderAlive()) Shizuku.getUid() else android.os.Process.myUid()
      } catch (_: Throwable) {
        android.os.Process.myUid()
      }

  fun registerListeners(onReceived: () -> Unit, onDead: () -> Unit) {
    unregisterListeners()
    val recv = Shizuku.OnBinderReceivedListener { onReceived() }
    val dead = Shizuku.OnBinderDeadListener { onDead() }
    receivedListener = recv
    deadListener = dead
    Shizuku.addBinderReceivedListenerSticky(recv)
    Shizuku.addBinderDeadListener(dead)
  }

  fun unregisterListeners() {
    receivedListener?.let { Shizuku.removeBinderReceivedListener(it) }
    deadListener?.let { Shizuku.removeBinderDeadListener(it) }
    receivedListener = null
    deadListener = null
  }
}
