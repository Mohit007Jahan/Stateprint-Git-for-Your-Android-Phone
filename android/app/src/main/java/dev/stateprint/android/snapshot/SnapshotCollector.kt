package dev.stateprint.android.snapshot

import dev.stateprint.android.domain.model.AppOpRecord
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.CategoryCoverage
import dev.stateprint.android.domain.model.PackageRecord
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.SnapshotPayload
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.repository.PrivilegedBackend
import dev.stateprint.android.security.SensitiveDataFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

data class CollectedSnapshotData(
    val payload: SnapshotPayload,
    val coverage: List<CategoryCoverage>,
    val complete: Boolean,
)

class SnapshotCollector(private val backend: PrivilegedBackend) {

  suspend fun collect(
      selectedCategories: Set<SnapshotCategory>,
      selectedAppOpsPackages: List<String>,
      onProgress: (SnapshotCategory, String, Int, Int, String) -> Unit = { _, _, _, _, _ -> },
  ): CollectedSnapshotData {
    val totalSteps = SnapshotCategory.entries.size
    var step = 0

    var settings = emptyList<SettingRecord>()
    var packages = emptyList<PackageRecord>()
    var appOps = emptyList<AppOpRecord>()
    val coverage = mutableListOf<CategoryCoverage>()

    // 1. System Settings
    step++
    coroutineContext.ensureActive()
    if (SnapshotCategory.SYSTEM_SETTINGS !in selectedCategories) {
      coverage.add(
          CategoryCoverage(
              category = SnapshotCategory.SYSTEM_SETTINGS,
              captureStatus = CaptureStatus.NOT_SELECTED,
              recordCount = 0,
              categoryHash = SnapshotHasher.sha256Hex("NOT_SELECTED"),
              message = "Not selected for this snapshot",
          )
      )
    } else {
      onProgress(
          SnapshotCategory.SYSTEM_SETTINGS,
          "CAPTURING",
          step,
          totalSteps,
          "Inspecting allowlisted system settings",
      )
      try {
        settings = backend.inspectSystemSettings("ALL")
        val hasFailures = settings.any { it.captureStatus == CaptureStatus.FAILED }
        val status =
            when {
              settings.isEmpty() -> CaptureStatus.UNAVAILABLE
              hasFailures -> CaptureStatus.FAILED
              settings.all { it.captureStatus == CaptureStatus.UNSUPPORTED } ->
                  CaptureStatus.UNSUPPORTED
              else -> CaptureStatus.CAPTURED
            }
        coverage.add(
            CategoryCoverage(
                category = SnapshotCategory.SYSTEM_SETTINGS,
                captureStatus = status,
                recordCount = settings.size,
                categoryHash =
                    SnapshotHasher.sha256Hex(
                        SnapshotSerializer.serializeSettingsCanonical(settings).toString()
                    ),
                message =
                    if (status == CaptureStatus.CAPTURED) "Captured ${settings.size} settings"
                    else "One or more settings failed or were unavailable",
            )
        )
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        val code = (t as? StateprintException)?.code ?: StateprintErrorCode.OPERATION_FAILED
        coverage.add(
            CategoryCoverage(
                category = SnapshotCategory.SYSTEM_SETTINGS,
                captureStatus = CaptureStatus.FAILED,
                recordCount = 0,
                categoryHash = SnapshotHasher.sha256Hex("FAILED"),
                errorCode = code,
                message = t.message ?: "Settings inspection failed",
            )
        )
      }
    }

    // 2. Installed Packages (paginated)
    step++
    coroutineContext.ensureActive()
    if (SnapshotCategory.PACKAGES !in selectedCategories) {
      coverage.add(
          CategoryCoverage(
              category = SnapshotCategory.PACKAGES,
              captureStatus = CaptureStatus.NOT_SELECTED,
              recordCount = 0,
              categoryHash = SnapshotHasher.sha256Hex("NOT_SELECTED"),
              message = "Not selected for this snapshot",
          )
      )
    } else {
      onProgress(
          SnapshotCategory.PACKAGES,
          "CAPTURING",
          step,
          totalSteps,
          "Collecting paginated package inventory",
      )
      try {
        val collected = mutableListOf<PackageRecord>()
        var cursor: String? = null
        var completeInventory = true
        var lastWarning: String? = null
        var guard = 0
        do {
          coroutineContext.ensureActive()
          val page = backend.inspectPackages(cursor, 250)
          collected.addAll(page.packages)
          cursor = page.nextCursor
          if (!page.complete && cursor == null) {
            completeInventory = false
          }
          if (page.warning != null) {
            lastWarning = page.warning
          }
          guard++
        } while (cursor != null && guard < 200)

        packages = collected
        val status =
            when {
              packages.isEmpty() && lastWarning != null -> CaptureStatus.FAILED
              !completeInventory -> CaptureStatus.UNAVAILABLE
              else -> CaptureStatus.CAPTURED
            }
        coverage.add(
            CategoryCoverage(
                category = SnapshotCategory.PACKAGES,
                captureStatus = status,
                recordCount = packages.size,
                categoryHash =
                    SnapshotHasher.sha256Hex(
                        SnapshotSerializer.serializePackagesCanonical(packages).toString()
                    ),
                message = lastWarning ?: "Captured ${packages.size} packages",
            )
        )
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        val code = (t as? StateprintException)?.code ?: StateprintErrorCode.OPERATION_FAILED
        coverage.add(
            CategoryCoverage(
                category = SnapshotCategory.PACKAGES,
                captureStatus = CaptureStatus.FAILED,
                recordCount = 0,
                categoryHash = SnapshotHasher.sha256Hex("FAILED"),
                errorCode = code,
                message = t.message ?: "Package inspection failed",
            )
        )
      }
    }

    // 3. Read-only AppOps
    step++
    coroutineContext.ensureActive()
    if (SnapshotCategory.APP_OPS !in selectedCategories) {
      coverage.add(
          CategoryCoverage(
              category = SnapshotCategory.APP_OPS,
              captureStatus = CaptureStatus.NOT_SELECTED,
              recordCount = 0,
              categoryHash = SnapshotHasher.sha256Hex("NOT_SELECTED"),
              message = "Not selected for this snapshot",
          )
      )
    } else if (selectedAppOpsPackages.isEmpty()) {
      coverage.add(
          CategoryCoverage(
              category = SnapshotCategory.APP_OPS,
              captureStatus = CaptureStatus.UNAVAILABLE,
              recordCount = 0,
              categoryHash = SnapshotHasher.sha256Hex("NO_PACKAGES"),
              message = "No target packages specified for AppOps inspection",
          )
      )
    } else {
      onProgress(
          SnapshotCategory.APP_OPS,
          "CAPTURING",
          step,
          totalSteps,
          "Inspecting read-only AppOps for ${selectedAppOpsPackages.size} package(s)",
      )
      try {
        val collectedOps = mutableListOf<AppOpRecord>()
        for (pkg in selectedAppOpsPackages.distinct()) {
          coroutineContext.ensureActive()
          collectedOps.addAll(backend.inspectAppOps(pkg))
        }
        appOps = collectedOps
        val anyFailed = appOps.any { it.captureStatus == CaptureStatus.FAILED }
        val anyUnavailable = appOps.any { it.captureStatus == CaptureStatus.UNAVAILABLE }
        val status =
            when {
              anyFailed -> CaptureStatus.FAILED
              anyUnavailable -> CaptureStatus.UNAVAILABLE
              else -> CaptureStatus.CAPTURED
            }
        coverage.add(
            CategoryCoverage(
                category = SnapshotCategory.APP_OPS,
                captureStatus = status,
                recordCount = appOps.size,
                categoryHash =
                    SnapshotHasher.sha256Hex(
                        SnapshotSerializer.canonicalAppOpsHashInput(appOps)
                    ),
                message = "Captured ${appOps.size} AppOps entries",
            )
        )
      } catch (ce: CancellationException) {
        throw ce
      } catch (t: Throwable) {
        val code = (t as? StateprintException)?.code ?: StateprintErrorCode.OPERATION_FAILED
        coverage.add(
            CategoryCoverage(
                category = SnapshotCategory.APP_OPS,
                captureStatus = CaptureStatus.FAILED,
                recordCount = 0,
                categoryHash = SnapshotHasher.sha256Hex("FAILED"),
                errorCode = code,
                message = t.message ?: "AppOps inspection failed",
            )
        )
      }
    }

    val filteredPayload =
        SensitiveDataFilter.filterPayload(
            SnapshotPayload(
                schemaVersion = 1,
                settings = settings,
                packages = packages,
                appOps = appOps,
            )
        )

    val allSelectedCaptured =
        selectedCategories.all { cat ->
          coverage.firstOrNull { it.category == cat }?.captureStatus == CaptureStatus.CAPTURED
        }

    return CollectedSnapshotData(
        payload = filteredPayload,
        coverage = coverage,
        complete = allSelectedCaptured,
    )
  }
}
