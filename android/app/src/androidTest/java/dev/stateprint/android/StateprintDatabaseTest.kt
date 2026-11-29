package dev.stateprint.android

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.stateprint.android.data.repository.RoomSnapshotRepository
import dev.stateprint.android.database.StateprintDatabase
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.CategoryCoverage
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.ParentLineageStatus
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.SettingValueType
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.SnapshotPayload
import dev.stateprint.android.security.KeystoreManager
import dev.stateprint.android.security.SnapshotCipher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StateprintDatabaseTest {
  private lateinit var db: StateprintDatabase
  private lateinit var repo: RoomSnapshotRepository

  @Before
  fun setup() {
    db =
        Room.inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                StateprintDatabase::class.java,
            )
            .build()
    repo = RoomSnapshotRepository(db, SnapshotCipher(KeystoreManager("dev.stateprint.test.v1")))
  }

  @After
  fun teardown() {
    db.close()
  }

  @Test
  fun persistsEncryptedSnapshotAndPreservesChildOnParentDelete() = runBlocking {
    val profile = DeviceProfile("Google", "Pixel 6", "oriole", "14", 34, "Google:Pixel 6:API34")
    val payload =
        SnapshotPayload(
            settings =
                listOf(
                    SettingRecord(
                        id = "settings.global.window_animation_scale",
                        label = "Window animation scale",
                        namespace = SettingNamespace.GLOBAL,
                        key = "window_animation_scale",
                        valueType = SettingValueType.FLOAT,
                        normalizedValue = "1.0",
                        rawValue = "1.0",
                        unit = "scale",
                        captureStatus = CaptureStatus.CAPTURED,
                        readable = true,
                        writable = true,
                        restorable = true,
                    )
                ),
            packages = emptyList(),
            appOps = emptyList(),
        )
    val parent =
        repo.saveSnapshot(
            Snapshot(
                id = "snap-parent-1",
                name = "Parent",
                description = "",
                createdAt = 1000L,
                parentSnapshotId = null,
                parentStatus = ParentLineageStatus.ROOT,
                deviceProfile = profile,
                schemaVersion = 1,
                applicationVersion = "1.0",
                complete = true,
                snapshotHash = "",
                categoryCoverage =
                    listOf(
                        CategoryCoverage(
                            SnapshotCategory.SYSTEM_SETTINGS,
                            CaptureStatus.CAPTURED,
                            1,
                            "h1",
                        )
                    ),
                tags = listOf("clean"),
                payload = payload,
            ),
            payload,
        )

    repo.saveSnapshot(
        parent.copy(
            id = "snap-child-2",
            name = "Child",
            createdAt = 2000L,
            parentSnapshotId = parent.id,
            parentStatus = ParentLineageStatus.LINKED,
        ),
        payload,
    )

    val loadedParent = repo.getSnapshot(parent.id)
    assertNotNull(loadedParent?.payload)
    assertEquals("1.0", loadedParent?.payload?.settings?.first()?.normalizedValue)

    assertTrue(repo.deleteSnapshot(parent.id))
    val child = repo.getSnapshot("snap-child-2")
    assertNotNull(child)
    assertNull(child?.parentSnapshotId)
    assertEquals(ParentLineageStatus.PARENT_UNAVAILABLE, child?.parentStatus)
  }
}
