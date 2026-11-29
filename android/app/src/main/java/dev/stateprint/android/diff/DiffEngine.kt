package dev.stateprint.android.diff

import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.ComparisonReport
import dev.stateprint.android.domain.model.DiffChangeType
import dev.stateprint.android.domain.model.DiffEntry
import dev.stateprint.android.domain.model.DiffSummary
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException

class DiffEngine {

  private fun effectiveStatus(
      recordStatus: CaptureStatus?,
      categoryStatus: CaptureStatus?,
  ): CaptureStatus? =
      recordStatus
          ?: when (categoryStatus) {
            null, CaptureStatus.CAPTURED -> null
            else -> categoryStatus
          }

  fun compare(snapshotA: Snapshot, snapshotB: Snapshot): ComparisonReport {
    val payloadA =
        snapshotA.payload
            ?: throw StateprintException(
                StateprintErrorCode.ENCRYPTION_ERROR,
                snapshotA.decryptionError ?: "Snapshot '${snapshotA.name}' payload is unavailable.",
            )
    val payloadB =
        snapshotB.payload
            ?: throw StateprintException(
                StateprintErrorCode.ENCRYPTION_ERROR,
                snapshotB.decryptionError ?: "Snapshot '${snapshotB.name}' payload is unavailable.",
            )

    val entries = mutableListOf<DiffEntry>()

    // 1. System Settings
    val settingsA = payloadA.settings.associateBy { it.id }
    val settingsB = payloadB.settings.associateBy { it.id }
    val allSettingIds = (settingsA.keys + settingsB.keys).sorted()
    val covSettingA =
        snapshotA.categoryCoverage.firstOrNull { it.category == SnapshotCategory.SYSTEM_SETTINGS }
            ?.captureStatus
    val covSettingB =
        snapshotB.categoryCoverage.firstOrNull { it.category == SnapshotCategory.SYSTEM_SETTINGS }
            ?.captureStatus

    for (id in allSettingIds) {
      val a = settingsA[id]
      val b = settingsB[id]
      val changeType =
          DiffClassifier.classify(
              statusA = effectiveStatus(a?.captureStatus, covSettingA),
              valA = a?.normalizedValue,
              statusB = effectiveStatus(b?.captureStatus, covSettingB),
              valB = b?.normalizedValue,
          )
      val restorable = (a?.restorable == true || b?.restorable == true)
      entries.add(
          DiffEntry(
              id = "diff-set-$id",
              category = SnapshotCategory.SYSTEM_SETTINGS,
              recordIdentifier = id,
              label = b?.label ?: a?.label ?: id,
              changeType = changeType,
              previousValue = a?.normalizedValue,
              currentValue = b?.normalizedValue,
              restorable = restorable,
              warning =
                  if (!restorable && changeType == DiffChangeType.MODIFIED) {
                    "Not supported for restoration in MVP"
                  } else {
                    null
                  },
              reason = b?.reason ?: a?.reason,
          )
      )
    }

    // 2. Installed Packages
    val pkgsA = payloadA.packages.associateBy { it.packageName }
    val pkgsB = payloadB.packages.associateBy { it.packageName }
    val allPkgs = (pkgsA.keys + pkgsB.keys).sorted()
    val covPkgA =
        snapshotA.categoryCoverage.firstOrNull { it.category == SnapshotCategory.PACKAGES }
            ?.captureStatus
    val covPkgB =
        snapshotB.categoryCoverage.firstOrNull { it.category == SnapshotCategory.PACKAGES }
            ?.captureStatus

    for (pkg in allPkgs) {
      val a = pkgsA[pkg]
      val b = pkgsB[pkg]
      val permA =
          if (a != null && a.grantedDangerousPermissions.isNotEmpty()) {
            " [perms: ${a.grantedDangerousPermissions.joinToString(",")}]"
          } else ""
      val permB =
          if (b != null && b.grantedDangerousPermissions.isNotEmpty()) {
            " [perms: ${b.grantedDangerousPermissions.joinToString(",")}]"
          } else ""
      val valA = a?.let { "${if (it.enabled) "Enabled" else "Disabled"} (v${it.versionName}/${it.versionCode})$permA" }
      val valB = b?.let { "${if (it.enabled) "Enabled" else "Disabled"} (v${it.versionName}/${it.versionCode})$permB" }
      val changeType =
          DiffClassifier.classify(
              statusA = effectiveStatus(a?.captureStatus, covPkgA),
              valA = valA,
              statusB = effectiveStatus(b?.captureStatus, covPkgB),
              valB = valB,
          )
      entries.add(
          DiffEntry(
              id = "diff-pkg-$pkg",
              category = SnapshotCategory.PACKAGES,
              recordIdentifier = pkg,
              label = b?.label ?: a?.label ?: pkg,
              changeType = changeType,
              previousValue = valA,
              currentValue = valB,
              restorable = false,
              warning =
                  if (changeType == DiffChangeType.MODIFIED ||
                      changeType == DiffChangeType.ADDED ||
                      changeType == DiffChangeType.REMOVED
                  ) {
                    "Package restoration not supported in current release"
                  } else {
                    null
                  },
          )
      )
    }

    // 3. Read-only AppOps
    val opsA = payloadA.appOps.associateBy { "${it.packageName}:${it.operationId}" }
    val opsB = payloadB.appOps.associateBy { "${it.packageName}:${it.operationId}" }
    val allOps = (opsA.keys + opsB.keys).sorted()
    val covOpsA =
        snapshotA.categoryCoverage.firstOrNull { it.category == SnapshotCategory.APP_OPS }
            ?.captureStatus
    val covOpsB =
        snapshotB.categoryCoverage.firstOrNull { it.category == SnapshotCategory.APP_OPS }
            ?.captureStatus

    for (key in allOps) {
      val a = opsA[key]
      val b = opsB[key]
      val changeType =
          DiffClassifier.classify(
              statusA = effectiveStatus(a?.captureStatus, covOpsA),
              valA = a?.mode?.name,
              statusB = effectiveStatus(b?.captureStatus, covOpsB),
              valB = b?.mode?.name,
          )
      entries.add(
          DiffEntry(
              id = "diff-op-$key",
              category = SnapshotCategory.APP_OPS,
              recordIdentifier = key,
              label = key,
              changeType = changeType,
              previousValue = a?.mode?.name,
              currentValue = b?.mode?.name,
              restorable = false,
              warning =
                  if (changeType == DiffChangeType.MODIFIED) {
                    "AppOps remain strictly read-only in MVP"
                  } else {
                    null
                  },
          )
      )
    }

    val summary =
        DiffSummary(
            added = entries.count { it.changeType == DiffChangeType.ADDED },
            removed = entries.count { it.changeType == DiffChangeType.REMOVED },
            modified = entries.count { it.changeType == DiffChangeType.MODIFIED },
            unchanged = entries.count { it.changeType == DiffChangeType.UNCHANGED },
            unsupported = entries.count { it.changeType == DiffChangeType.UNSUPPORTED },
            unknown = entries.count { it.changeType == DiffChangeType.UNKNOWN },
            notCaptured = entries.count { it.changeType == DiffChangeType.NOT_CAPTURED },
        )

    val identical =
        summary.added == 0 &&
            summary.removed == 0 &&
            summary.modified == 0 &&
            summary.unknown == 0

    return ComparisonReport(
        snapshotAId = snapshotA.id,
        snapshotBId = snapshotB.id,
        snapshotAName = snapshotA.name,
        snapshotBName = snapshotB.name,
        identical = identical,
        summary = summary,
        entries = entries,
    )
  }

  fun formatMarkdownChangelog(report: ComparisonReport): String {
    val sb = StringBuilder()
    sb.appendLine("# Stateprint Diff Changelog")
    sb.appendLine()
    sb.appendLine("- **Baseline (A):** ${report.snapshotAName} (`${report.snapshotAId}`)")
    sb.appendLine("- **Target (B):** ${report.snapshotBName} (`${report.snapshotBId}`)")
    sb.appendLine("- **Identical:** ${if (report.identical) "Yes" else "No"}")
    sb.appendLine(
        "- **Summary:** Modified: ${report.summary.modified}, Added: ${report.summary.added}, Removed: ${report.summary.removed}, Unchanged: ${report.summary.unchanged}, Unsupported: ${report.summary.unsupported}"
    )
    sb.appendLine()
    val changed =
        report.entries.filter {
          it.changeType != DiffChangeType.UNCHANGED
        }
    if (changed.isEmpty()) {
      sb.appendLine("_No configuration differences detected._")
    } else {
      sb.appendLine("## Changes (${changed.size})")
      sb.appendLine()
      sb.appendLine("| Category | Item | Change | Before | After |")
      sb.appendLine("| :--- | :--- | :--- | :--- | :--- |")
      changed.forEach { e ->
        sb.appendLine(
            "| ${e.category.name} | `${e.label}` (`${e.recordIdentifier}`) | ${e.changeType.name} | ${e.previousValue ?: "—"} | ${e.currentValue ?: "—"} |"
        )
      }
    }
    return sb.toString().trimEnd()
  }
}
