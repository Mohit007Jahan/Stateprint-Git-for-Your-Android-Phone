package dev.stateprint.android.security

import dev.stateprint.android.domain.FakePrivilegedBackend
import dev.stateprint.android.domain.model.ActivityRecord
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.ParentLineageStatus
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SettingRecord
import dev.stateprint.android.domain.model.SettingValueType
import dev.stateprint.android.domain.model.Snapshot
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.SnapshotPayload
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.repository.HistoryRepository
import dev.stateprint.android.domain.repository.SnapshotRepository
import dev.stateprint.android.snapshot.SnapshotHasher
import dev.stateprint.android.snapshot.SnapshotManager
import dev.stateprint.android.snapshot.SnapshotSerializer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class InMemoryKeyProvider(var keyPresent: Boolean = true) : CipherKeyProvider {
  private val key: SecretKey =
      KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

  override fun getOrCreateKey(): SecretKey {
    keyPresent = true
    return key
  }

  override fun getExistingKeyOrNull(): SecretKey? = if (keyPresent) key else null

  override fun isKeyStoreAvailable(): Boolean = true
}

class InMemorySnapshotRepository : SnapshotRepository {
  private val store = linkedMapOf<String, Pair<Snapshot, SnapshotPayload>>()
  private val flow = MutableStateFlow<List<Snapshot>>(emptyList())

  override suspend fun saveSnapshot(snapshot: Snapshot, payload: SnapshotPayload): Snapshot {
    val hash = SnapshotHasher.sha256Hex(SnapshotSerializer.serializePayload(payload))
    val saved = snapshot.copy(snapshotHash = hash, payload = payload)
    store[saved.id] = saved to payload
    flow.value = store.values.map { it.first }.sortedByDescending { it.createdAt }
    return saved
  }

  override suspend fun getSnapshot(snapshotId: String): Snapshot? {
    val pair = store[snapshotId] ?: return null
    return pair.first.copy(payload = pair.second)
  }

  override suspend fun listSnapshots(page: Int, pageSize: Int): Pair<List<Snapshot>, Int> {
    val all = store.values.map { it.first }.sortedByDescending { it.createdAt }
    return all.drop(page * pageSize).take(pageSize) to all.size
  }

  override suspend fun countIncompleteSnapshots(): Int =
      store.values.count { !it.first.complete }

  override suspend fun renameSnapshot(snapshotId: String, newName: String): Snapshot {
    val pair = store[snapshotId] ?: throw StateprintException(StateprintErrorCode.DATABASE_ERROR, "Missing")
    val updated = pair.first.copy(name = newName)
    store[snapshotId] = updated to pair.second
    return updated
  }

  override suspend fun addTag(snapshotId: String, tag: String): Snapshot {
    val pair = store[snapshotId]!!
    val updated = pair.first.copy(tags = (pair.first.tags + tag).distinct())
    store[snapshotId] = updated to pair.second
    return updated
  }

  override suspend fun removeTag(snapshotId: String, tag: String): Snapshot {
    val pair = store[snapshotId]!!
    val updated = pair.first.copy(tags = pair.first.tags - tag)
    store[snapshotId] = updated to pair.second
    return updated
  }

  override suspend fun deleteSnapshot(snapshotId: String): Boolean {
    val removed = store.remove(snapshotId) ?: return false
    store.entries.forEach { (id, pair) ->
      if (pair.first.parentSnapshotId == snapshotId) {
        store[id] =
            pair.first.copy(
                parentSnapshotId = null,
                parentStatus = ParentLineageStatus.PARENT_UNAVAILABLE,
            ) to pair.second
      }
    }
    return removed != null
  }

  override fun observeSnapshots(): Flow<List<Snapshot>> = flow
}

class InMemoryHistoryRepository : HistoryRepository {
  val items = mutableListOf<ActivityRecord>()

  override suspend fun recordActivity(activity: ActivityRecord) {
    items.add(0, activity)
  }

  override suspend fun listActivities(limit: Int): List<ActivityRecord> = items.take(limit)
}

class SecurityAndSnapshotTest {

  private fun pixelProfile() =
      DeviceProfile(
          manufacturer = "Google",
          model = "Pixel 6",
          deviceProduct = "oriole",
          androidRelease = "14",
          sdkLevel = 34,
          compatibilitySignature = "Google:Pixel 6:API34",
      )

  @Test
  fun snapshotCipherUsesUniqueIvsAndDetectsTamperingAndMissingKey() {
    val keyProvider = InMemoryKeyProvider()
    val cipher = SnapshotCipher(keyProvider)
    val plain = "{\"hello\":\"stateprint\"}".toByteArray()

    val enc1 = cipher.encrypt(plain)
    val enc2 = cipher.encrypt(plain)
    assertNotEquals(enc1.ivBase64, enc2.ivBase64)
    assertEquals(String(plain), String(cipher.decrypt(enc1)))

    // Tamper ciphertext byte
    val tampered = enc1.ciphertextBlob.copyOf().apply { this[0] = (this[0].toInt() xor 0xFF).toByte() }
    var tamperCaught = false
    try {
      cipher.decrypt(enc1.copy(ciphertextBlob = tampered))
    } catch (e: StateprintException) {
      tamperCaught = e.code == StateprintErrorCode.ENCRYPTION_ERROR
    }
    assertTrue(tamperCaught)

    // Missing key reports ENCRYPTION_ERROR explicitly
    keyProvider.keyPresent = false
    var missingCaught = false
    try {
      cipher.decrypt(enc1)
    } catch (e: StateprintException) {
      missingCaught = e.code == StateprintErrorCode.ENCRYPTION_ERROR
    }
    assertTrue(missingCaught)
  }

  @Test
  fun sensitiveDataFilterRejectsForbiddenFields() {
    val dirty =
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
                    ),
                    SettingRecord(
                        id = "bad.secret.token",
                        label = "Token",
                        namespace = SettingNamespace.SECURE,
                        key = "auth_token",
                        valueType = SettingValueType.STRING,
                        normalizedValue = "secret_value",
                        rawValue = "secret_value",
                        unit = "",
                        captureStatus = CaptureStatus.CAPTURED,
                        readable = true,
                        writable = false,
                        restorable = false,
                    ),
                ),
            packages = emptyList(),
            appOps = emptyList(),
        )
    val clean = SensitiveDataFilter.filterPayload(dirty)
    assertEquals(1, clean.settings.size)
    assertEquals("settings.global.window_animation_scale", clean.settings[0].id)
  }

  @Test
  fun snapshotManagerMaintainsLineageAndPreservesChildrenOnParentDelete() = runTest {
    val backend = FakePrivilegedBackend()
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val manager = SnapshotManager(backend, snapRepo, histRepo, "1.0") { pixelProfile() }

    val s1 =
        manager.createSnapshot(
            name = "Clean Configuration",
            description = "Initial baseline",
            categories = setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES),
            selectedAppOpsPackages = emptyList(),
            tags = listOf("clean"),
        )
    assertTrue(s1.complete)
    assertNull(s1.parentSnapshotId)
    assertEquals(ParentLineageStatus.ROOT, s1.parentStatus)

    backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"] = "0.5"
    val s2 =
        manager.createSnapshot(
            name = "Modified Configuration",
            description = "Faster animations",
            categories = setOf(SnapshotCategory.SYSTEM_SETTINGS, SnapshotCategory.PACKAGES),
            selectedAppOpsPackages = emptyList(),
            tags = emptyList(),
        )
    assertEquals(s1.id, s2.parentSnapshotId)
    assertEquals(ParentLineageStatus.LINKED, s2.parentStatus)

    assertTrue(manager.deleteSnapshot(s1.id))
    val childAfterDelete = manager.getSnapshot(s2.id)
    assertNotNull(childAfterDelete)
    assertNull(childAfterDelete.parentSnapshotId)
    assertEquals(ParentLineageStatus.PARENT_UNAVAILABLE, childAfterDelete.parentStatus)
  }

  @Test
  fun snapshotManagerMarksSnapshotIncompleteWhenShizukuDisconnected() = runTest {
    val backend = FakePrivilegedBackend(connected = false)
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val manager = SnapshotManager(backend, snapRepo, histRepo, "1.0") { pixelProfile() }

    val incompleteSnap =
        manager.createSnapshot(
            name = "Disconnected Attempt",
            description = "",
            categories = setOf(SnapshotCategory.SYSTEM_SETTINGS),
            selectedAppOpsPackages = emptyList(),
            tags = emptyList(),
        )
    assertFalse(incompleteSnap.complete)
    assertEquals(
        CaptureStatus.FAILED,
        incompleteSnap.categoryCoverage.first { it.category == SnapshotCategory.SYSTEM_SETTINGS }.captureStatus,
    )
  }
}
