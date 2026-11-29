package dev.stateprint.android.export

import dev.stateprint.android.domain.FakePrivilegedBackend
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.security.InMemoryHistoryRepository
import dev.stateprint.android.security.InMemorySnapshotRepository
import dev.stateprint.android.snapshot.SnapshotManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExportImportTest {

  private fun profile() =
      DeviceProfile("Google", "Pixel 6", "oriole", "14", 34, "Google:Pixel 6:API34")

  @Test
  fun encryptedExportAndImportRoundtripPreservesDeviceState() = runTest {
    val backend = FakePrivilegedBackend()
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val snapMgr = SnapshotManager(backend, snapRepo, histRepo, "1.0") { profile() }

    val original =
        snapMgr.createSnapshot(
            "Clean Configuration",
            "Export test",
            setOf(SnapshotCategory.SYSTEM_SETTINGS),
            emptyList(),
            emptyList(),
        )

    // Modify device setting after snapshot so we prove import never changes device state
    backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"] = "0.5"

    val exporter = ExportManager(snapRepo, histRepo)
    val archiveBytes = exporter.buildEncryptedArchiveBytes(original.id, "StrongPass123!")

    val importer = ImportManager(snapRepo, histRepo, { profile() })
    val validation = importer.validateArchive(archiveBytes)
    assertTrue(validation.valid)
    assertTrue(validation.duplicateSnapshotExists)

    val imported = importer.importArchive(archiveBytes, "StrongPass123!")
    assertNotEquals(original.id, imported.id)
    assertTrue("imported" in imported.tags)
    // Device state remained untouched at 0.5
    assertEquals("0.5", backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"])
  }

  @Test
  fun wrongPasswordAndTamperedPayloadAreRejected() = runTest {
    val backend = FakePrivilegedBackend()
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val snapMgr = SnapshotManager(backend, snapRepo, histRepo, "1.0") { profile() }
    val snap = snapMgr.createSnapshot("S1", "", setOf(SnapshotCategory.SYSTEM_SETTINGS), emptyList(), emptyList())

    val exporter = ExportManager(snapRepo, histRepo)
    val archiveBytes = exporter.buildEncryptedArchiveBytes(snap.id, "CorrectPassword1")
    val importer = ImportManager(snapRepo, histRepo, { profile() })

    var wrongPwCaught = false
    try {
      importer.importArchive(archiveBytes, "WrongPassword99")
    } catch (e: StateprintException) {
      wrongPwCaught = e.code == StateprintErrorCode.IMPORT_INVALID
    }
    assertTrue(wrongPwCaught)

    // Corrupt a byte near the end of archive
    val corrupted = archiveBytes.copyOf().apply { this[size / 2] = (this[size / 2].toInt() xor 0x55).toByte() }
    val valResult = importer.validateArchive(corrupted)
    assertFalse(valResult.valid)
  }

  @Test
  fun rejectsPathTraversalArchive() = runTest {
    val baos = ByteArrayOutputStream()
    ZipOutputStream(baos).use { zos ->
      zos.putNextEntry(ZipEntry("../../etc/passwd"))
      zos.write("evil".toByteArray())
      zos.closeEntry()
    }
    val importer =
        ImportManager(InMemorySnapshotRepository(), InMemoryHistoryRepository(), { profile() })
    val validation = importer.validateArchive(baos.toByteArray())
    assertFalse(validation.valid)
  }
}
