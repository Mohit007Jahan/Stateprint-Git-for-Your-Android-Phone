package dev.stateprint.android.privileged

import android.content.Context
import android.os.Build
import android.os.Process
import dev.stateprint.android.domain.model.Capability
import dev.stateprint.android.domain.model.CapabilityReport
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.ExecutionIdentity
import dev.stateprint.android.domain.model.RiskLevel
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy

/**
 * Evaluates every capability individually from actual UID, API level, and live read probes.
 * Never assumes write capability solely because Shizuku is connected.
 */
class CapabilityDetector(
    private val context: Context?,
    private val settingsBackend: SystemSettingsBackend,
    private val packageBackend: PackageInspectionBackend,
) {

  fun detect(): CapabilityReport {
    val uid = Process.myUid()
    val identity =
        when (uid) {
          0 -> ExecutionIdentity.ROOT
          2000 -> ExecutionIdentity.SHELL
          else -> ExecutionIdentity.NORMAL_APP
        }
    val hasPrivilegedUid = identity == ExecutionIdentity.SHELL || identity == ExecutionIdentity.ROOT
    val capabilities = mutableListOf<Capability>()

    // 1. Probe each allowlisted system setting individually
    for (spec in RestoreAllowlistPolicy.specs) {
      val apiSupported =
          Build.VERSION.SDK_INT >= spec.minApi &&
              (spec.maxApi == null || Build.VERSION.SDK_INT <= spec.maxApi)
      val (_, readErr) = if (apiSupported) settingsBackend.readRawSetting(spec.namespace, spec.key) else (null to "API unsupported")
      val readable = apiSupported && readErr == null
      val writable = readable && hasPrivilegedUid && spec.restoreEnabledInMvp

      val reason =
          when {
            !apiSupported -> "Requires Android API ${spec.minApi}+"
            readErr != null -> "Read probe failed: $readErr"
            !spec.restoreEnabledInMvp ->
                "Read probe succeeded; restoration disabled pending device-specific verification"
            !hasPrivilegedUid ->
                "Readable from normal app, but write/restore requires Shizuku UID 2000 or UID 0"
            else -> "Verified readable and allowlisted for safe write/restore on $identity"
          }

      capabilities.add(
          Capability(
              id = spec.id,
              name = spec.label,
              category = "SYSTEM_SETTINGS",
              available = readable,
              readable = readable,
              writable = writable,
              restorable = writable,
              executionIdentity = identity,
              minimumAndroidVersion = spec.minApi,
              maximumAndroidVersion = spec.maxApi,
              tested = true,
              reason = reason,
              riskLevel = if (spec.restoreEnabledInMvp) RiskLevel.LOW else RiskLevel.MODERATE,
              requiredPermission = "Shizuku (UID 2000/0) for write; ContentResolver/settings for read",
          )
      )
    }

    // 2. Package inventory probe (read-only, fast count without resolving 400+ APK labels)
    val (pkgCount, pkgWarn) = packageBackend.countPackagesFast()
    val pkgReadable = pkgCount > 0 || pkgWarn == null
    capabilities.add(
        Capability(
            id = "packages.inventory.read",
            name = "Installed Package Inventory",
            category = "APPLICATIONS",
            available = pkgReadable,
            readable = pkgReadable,
            writable = false,
            restorable = false,
            executionIdentity = identity,
            minimumAndroidVersion = 24,
            maximumAndroidVersion = null,
            tested = true,
            reason =
                pkgWarn
                    ?: "Observed $pkgCount packages for current user (read-only in MVP)",
            riskLevel = RiskLevel.SAFE_READ,
            requiredPermission = "QUERY_ALL_PACKAGES",
        )
    )

    // 3. Explicit blocked/unsupported boundaries
    capabilities.add(
        Capability(
            id = "packages.state.disable_or_uninstall",
            name = "Disable / Uninstall Packages",
            category = "APPLICATIONS",
            available = false,
            readable = false,
            writable = false,
            restorable = false,
            executionIdentity = ExecutionIdentity.UNSUPPORTED,
            minimumAndroidVersion = 24,
            maximumAndroidVersion = null,
            tested = true,
            reason = "Intentionally blocked in MVP for device safety",
            riskLevel = RiskLevel.BLOCKED,
            requiredPermission = "Blocked by policy",
        )
    )

    // 4. AppOps read-only probe
    val appOpsProbe =
        if (hasPrivilegedUid) {
          SafeCommandExecutor.execute(
              SafeOperationRegistry.buildAppOpsGetArgs(context?.packageName ?: "dev.stateprint.android")
          )
        } else {
          null
        }
    val appOpsReadable = hasPrivilegedUid && appOpsProbe != null && !appOpsProbe.timedOut && appOpsProbe.exitCode == 0
    capabilities.add(
        Capability(
            id = "appops.inspect.read",
            name = "AppOps Inspection (Read-Only)",
            category = "APPOPS",
            available = appOpsReadable,
            readable = appOpsReadable,
            writable = false,
            restorable = false,
            executionIdentity = if (appOpsReadable) identity else ExecutionIdentity.UNSUPPORTED,
            minimumAndroidVersion = 24,
            maximumAndroidVersion = null,
            tested = true,
            reason =
                if (appOpsReadable) "Read-only AppOps probe succeeded under $identity"
                else "Requires active Shizuku UID 2000 or UID 0 service",
            riskLevel = RiskLevel.SAFE_READ,
            requiredPermission = "Shizuku (UID 2000/0)",
        )
    )

    capabilities.add(
        Capability(
            id = "appops.modify",
            name = "Modify AppOps",
            category = "APPOPS",
            available = false,
            readable = false,
            writable = false,
            restorable = false,
            executionIdentity = ExecutionIdentity.UNSUPPORTED,
            minimumAndroidVersion = 24,
            maximumAndroidVersion = null,
            tested = true,
            reason = "AppOps remain strictly read-only in MVP",
            riskLevel = RiskLevel.BLOCKED,
            requiredPermission = "Blocked by policy",
        )
    )

    capabilities.add(
        Capability(
            id = "appdata.private.inspect",
            name = "Private Application Data",
            category = "PRIVATE_APP_DATA",
            available = false,
            readable = false,
            writable = false,
            restorable = false,
            executionIdentity = ExecutionIdentity.UNSUPPORTED,
            minimumAndroidVersion = 24,
            maximumAndroidVersion = null,
            tested = true,
            reason = "Private app directories and databases are never accessed by Stateprint",
            riskLevel = RiskLevel.BLOCKED,
            requiredPermission = "Blocked by policy",
        )
    )

    return CapabilityReport(
        inspectedAt = System.currentTimeMillis(),
        executionUid = uid,
        executionIdentity = identity,
        capabilities = capabilities,
    )
  }
}
