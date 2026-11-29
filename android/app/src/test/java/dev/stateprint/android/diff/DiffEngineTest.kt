package dev.stateprint.android.diff

import dev.stateprint.android.domain.FakePrivilegedBackend
import dev.stateprint.android.domain.model.AppOpMode
import dev.stateprint.android.domain.model.AppOpRecord
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.PackageRecord
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.security.InMemoryHistoryRepository
import dev.stateprint.android.security.InMemorySnapshotRepository
import dev.stateprint.android.snapshot.SnapshotManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiffEngineTest {
  private val engine = DiffEngine()

  private fun profile() =
      DeviceProfile("Google", "Pixel 6", "oriole", "14", 34, "Google:Pixel 6:API34")

  @Test
  fun identicalSnapshotsProduceZeroModifications() = runTest {
    val backend = FakePrivilegedBackend()
    val mgr =
        SnapshotManager(backend, InMemorySnapshotRepository(), InMemoryHistoryRepository(), "1.0") {
          profile()
        }
    val s1 =
        mgr.createSnapshot(
            "A",
            "",
            setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES),
            emptyList(),
            emptyList(),
        )
    val s2 =
        mgr.createSnapshot(
            "B",
            "",
            setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES),
            emptyList(),
            emptyList(),
        )

    val report = engine.compare(s1, s2)
    assertTrue(report.identical)
    assertEquals(0, report.summary.modified)
    assertEquals(0, report.summary.added)
    assertEquals(0, report.summary.removed)
  }

  @Test
  fun detectsModifiedSettingsAddedPackageAndReadOnlyAppOpChanges() = runTest {
    val backend = FakePrivilegedBackend()
    val mgr =
        SnapshotManager(backend, InMemorySnapshotRepository(), InMemoryHistoryRepository(), "1.0") {
          profile()
        }
    val s1 =
        mgr.createSnapshot(
            "Clean",
            "",
            setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES, SnapshotCategory.APP_OPS),
            listOf("org.example.notes"),
            emptyList(),
        )

    backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"] = "0.5"
    backend.packagesList.add(
        PackageRecord(
            packageName = "org.example.added",
            label = "Added App",
            versionName = "1.0",
            versionCode = 1L,
            isSystemApp = false,
            enabled = true,
            installedForCurrentUser = true,
            protectedPackage = false,
            captureStatus = CaptureStatus.CAPTURED,
        )
    )
    backend.appOpsMap["org.example.notes"] =
        listOf(
            AppOpRecord(
                packageName = "org.example.notes",
                operationId = "POST_NOTIFICATION",
                mode = AppOpMode.IGNORED,
                rawMode = "ignore",
                captureStatus = CaptureStatus.CAPTURED,
                observedAt = 2L,
                source = "test",
            )
        )

    val s2 =
        mgr.createSnapshot(
            "Modified",
            "",
            setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES, SnapshotCategory.APP_OPS),
            listOf("org.example.notes"),
            emptyList(),
        )

    val report = engine.compare(s1, s2)
    assertFalse(report.identical)
    assertEquals(2, report.summary.modified)
    assertEquals(1, report.summary.added)

    val animDiff =
        report.entries.first { it.recordIdentifier == "settings.global.window_animation_scale" }
    assertEquals("1.0", animDiff.previousValue)
    assertEquals("0.5", animDiff.currentValue)
    assertTrue(animDiff.restorable)

    val appOpDiff =
        report.entries.first { it.recordIdentifier == "org.example.notes:POST_NOTIFICATION" }
    assertFalse(appOpDiff.restorable)

    val markdown = engine.formatMarkdownChangelog(report)
    assertTrue(markdown.contains("# Stateprint Diff Changelog"))
    assertTrue(markdown.contains("settings.global.window_animation_scale"))
  }

  @Test
  fun detectsDangerousPermissionGrantChangesOnExistingPackage() = runTest {
    val backend = FakePrivilegedBackend()
    val mgr =
        SnapshotManager(backend, InMemorySnapshotRepository(), InMemoryHistoryRepository(), "1.0") {
          profile()
        }
    val before =
        mgr.createSnapshot(
            "BeforePerm",
            "",
            setOf(SnapshotCategory.PACKAGES),
            emptyList(),
            emptyList(),
        )
    backend.packagesList[0] =
        backend.packagesList[0].copy(
            grantedDangerousPermissions = listOf("ACCESS_BACKGROUND_LOCATION", "CAMERA")
        )
    val after =
        mgr.createSnapshot(
            "AfterPerm",
            "",
            setOf(SnapshotCategory.PACKAGES),
            emptyList(),
            emptyList(),
        )

    val report = engine.compare(before, after)
    assertEquals(1, report.summary.modified)
    assertTrue(
        report.entries
            .first { it.recordIdentifier == backend.packagesList[0].packageName }
            .currentValue!!
            .contains("ACCESS_BACKGROUND_LOCATION")
    )
  }
}
