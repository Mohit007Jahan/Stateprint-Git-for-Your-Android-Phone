package dev.stateprint.android.privileged

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.PackageInventoryPage
import dev.stateprint.android.domain.model.PackageRecord
import dev.stateprint.android.domain.policy.ProtectedPackagePolicy

class PackageInspectionBackend(private val context: Context?) {

  @Volatile private var cachedInventory: Pair<Long, List<PackageInfo>>? = null
  @Volatile private var cachedDefaultLauncher: String? = null

  private fun getInstalledSnapshot(pm: PackageManager): List<PackageInfo> {
    val now = System.currentTimeMillis()
    val cached = cachedInventory
    if (cached != null && now - cached.first < 10_000L) {
      return cached.second
    }
    val flags = (PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_PERMISSIONS).toLong()
    val installed =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(flags))
        } else {
          @Suppress("DEPRECATION")
          pm.getInstalledPackages(
              PackageManager.MATCH_DISABLED_COMPONENTS or PackageManager.GET_PERMISSIONS
          )
        }
    val sorted = installed.sortedBy { it.packageName }
    cachedInventory = now to sorted
    return sorted
  }

  fun countPackagesFast(): Pair<Int, String?> {
    val pm = context?.packageManager
        ?: return 0 to "PackageManager context unavailable in current service context"
    return try {
      getInstalledSnapshot(pm).size to null
    } catch (t: Throwable) {
      0 to "Package inspection failed: ${t.message}"
    }
  }

  fun inspectPackages(cursor: String?, requestedPageSize: Int): PackageInventoryPage {
    val pm = context?.packageManager
    if (pm == null) {
      return PackageInventoryPage(
          packages = emptyList(),
          nextCursor = null,
          totalObserved = 0,
          complete = false,
          warning = "PackageManager context unavailable in current service context",
      )
    }

    val pageSize = requestedPageSize.coerceIn(1, 500)
    val offset = cursor?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    val defaultLauncher = cachedDefaultLauncher ?: resolveDefaultLauncher(pm).also { cachedDefaultLauncher = it }
    val activeImes = readSecureTokens("enabled_input_methods")
    val activeAccessibility = readSecureTokens("enabled_accessibility_services")

    val sorted: List<PackageInfo> =
        try {
          getInstalledSnapshot(pm)
        } catch (t: Throwable) {
          return PackageInventoryPage(
              packages = emptyList(),
              nextCursor = null,
              totalObserved = 0,
              complete = false,
              warning = "Package inspection failed: ${t.message}",
          )
        }

    val slice = sorted.drop(offset).take(pageSize)
    val nextCursor =
        if (offset + slice.size < sorted.size) (offset + slice.size).toString() else null

    val records =
        slice.map { pkgInfo ->
          val appInfo = pkgInfo.applicationInfo
          val isSystem =
              appInfo != null &&
                  ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                      (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0)
          val label =
              if (appInfo != null) {
                try {
                  pm.getApplicationLabel(appInfo).toString()
                } catch (_: Throwable) {
                  pkgInfo.packageName
                }
              } else {
                pkgInfo.packageName
              }
          val versionCode =
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
              } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
              }
          val enabled = appInfo?.enabled ?: true
          val protection =
              ProtectedPackagePolicy.assess(
                  packageName = pkgInfo.packageName,
                  isSystemApp = isSystem,
                  isDefaultLauncher = pkgInfo.packageName == defaultLauncher,
                  isActiveInputMethod = activeImes.any { it.startsWith("${pkgInfo.packageName}/") },
                  isActiveAccessibilityService =
                      activeAccessibility.any { it.startsWith("${pkgInfo.packageName}/") },
              )
          val grantedDangerous = extractGrantedDangerousPermissions(pkgInfo)
          PackageRecord(
              packageName = pkgInfo.packageName,
              label = label,
              versionName = pkgInfo.versionName ?: "",
              versionCode = versionCode,
              isSystemApp = isSystem,
              enabled = enabled,
              installedForCurrentUser = true,
              protectedPackage = protection.protectedPackage,
              protectionReason = protection.reason,
              captureStatus = CaptureStatus.CAPTURED,
              grantedDangerousPermissions = grantedDangerous,
          )
        }

    return PackageInventoryPage(
        packages = records,
        nextCursor = nextCursor,
        totalObserved = sorted.size,
        complete = nextCursor == null,
        warning = null,
    )
  }

  private fun extractGrantedDangerousPermissions(pkgInfo: PackageInfo): List<String> {
    val req = pkgInfo.requestedPermissions ?: return emptyList()
    val flags = pkgInfo.requestedPermissionsFlags ?: return emptyList()
    val out = ArrayList<String>()
    val count = minOf(req.size, flags.size)
    for (i in 0 until count) {
      if ((flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) == 0) continue
      val p = req[i] ?: continue
      if (p in TRACKED_DANGEROUS_PERMS) {
        out.add(p.substringAfterLast('.'))
      }
    }
    return out.sorted()
  }

  fun collectDeviceRolesSummary(): Map<String, String> {
    val pm = context?.packageManager
    val launcher = pm?.let { resolveDefaultLauncher(it) } ?: "Unknown"
    val browser = pm?.let { resolveDefaultBrowser(it) } ?: "Unknown"
    val activeImes = readSecureTokens("enabled_input_methods").joinToString(", ").ifEmpty { "None" }
    val activeAcc = readSecureTokens("enabled_accessibility_services").joinToString(", ").ifEmpty { "None" }
    return mapOf(
        "defaultLauncher" to launcher,
        "defaultBrowser" to browser,
        "enabledInputMethods" to activeImes,
        "enabledAccessibilityServices" to activeAcc,
    )
  }

  private fun resolveDefaultBrowser(pm: PackageManager): String? {
    return try {
      val intent =
          Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))
              .addCategory(Intent.CATEGORY_BROWSABLE)
      val resolved =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0L))
          } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, 0)
          }
      resolved?.activityInfo?.packageName
    } catch (_: Throwable) {
      null
    }
  }

  companion object {
    private val TRACKED_DANGEROUS_PERMS =
        setOf(
            "android.permission.CAMERA",
            "android.permission.RECORD_AUDIO",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_BACKGROUND_LOCATION",
            "android.permission.READ_CONTACTS",
            "android.permission.READ_CALL_LOG",
            "android.permission.READ_SMS",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.BODY_SENSORS",
        )
  }

  private fun resolveDefaultLauncher(pm: PackageManager): String? {
    return try {
      val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
      val resolved =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
          } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(homeIntent, 0)
          }
      resolved?.activityInfo?.packageName
    } catch (_: Throwable) {
      null
    }
  }

  private fun readSecureTokens(key: String): Set<String> {
    val resolver = context?.contentResolver ?: return emptySet()
    return try {
      val raw = Settings.Secure.getString(resolver, key) ?: return emptySet()
      raw.split(':').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    } catch (_: Throwable) {
      emptySet()
    }
  }
}
