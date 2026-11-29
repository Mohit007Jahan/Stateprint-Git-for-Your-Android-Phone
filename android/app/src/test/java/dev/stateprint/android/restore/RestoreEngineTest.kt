package dev.stateprint.android.restore

import dev.stateprint.android.domain.FakePrivilegedBackend
import dev.stateprint.android.domain.model.DeviceProfile
import dev.stateprint.android.domain.model.RestoreOperationStatus
import dev.stateprint.android.domain.model.RestoreSession
import dev.stateprint.android.domain.model.RestoreSessionStatus
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SnapshotCategory
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.repository.RestoreRepository
import dev.stateprint.android.security.InMemoryHistoryRepository
import dev.stateprint.android.security.InMemorySnapshotRepository
import dev.stateprint.android.snapshot.SnapshotManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InMemoryRestoreRepository : RestoreRepository {
  val sessions = linkedMapOf<String, RestoreSession>()

  override suspend fun saveSession(session: RestoreSession) {
    sessions[session.sessionId] = session
  }

  override suspend fun getSession(sessionId: String): RestoreSession? = sessions[sessionId]

  override suspend fun getInterruptedSessions(): List<RestoreSession> =
      sessions.values.filter {
        it.status in
            setOf(
                RestoreSessionStatus.PREPARING,
                RestoreSessionStatus.VALIDATING,
                RestoreSessionStatus.SAFETY_SNAPSHOT_CREATED,
                RestoreSessionStatus.EXECUTING,
                RestoreSessionStatus.VERIFYING,
                RestoreSessionStatus.RECOVERY_REQUIRED,
                RestoreSessionStatus.COMPENSATING,
            )
      }

  override suspend fun clearAll() {
    sessions.clear()
  }
}

class RestoreEngineTest {

  private fun profile() =
      DeviceProfile("Google", "Pixel 6", "oriole", "14", 34, "Google:Pixel 6:API34")

  @Test
  fun happyPathCreatesSafetySnapshotAppliesRestoresAndVerifies() = runTest {
    val backend = FakePrivilegedBackend()
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val rstRepo = InMemoryRestoreRepository()
    val snapMgr = SnapshotManager(backend, snapRepo, histRepo, "1.0") { profile() }

    val baseline =
        snapMgr.createSnapshot(
            "Clean Configuration",
            "",
            setOf(SnapshotCategory.SYSTEM_SETTINGS),
            emptyList(),
            emptyList(),
        )

    backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"] = "0.5"
    backend.settingsStore[SettingNamespace.SYSTEM to "screen_off_timeout"] = "120000"

    val planner = RestorePlanner(backend) { profile() }
    val plan = planner.buildPlan(baseline)
    val verifiedPlan = planner.consumeVerifiedPlan(plan.planId, plan.confirmationToken)

    val executor = RestoreExecutor(backend, snapMgr, rstRepo, histRepo)
    val session = executor.execute(verifiedPlan)

    assertEquals(RestoreSessionStatus.COMPLETED, session.status)
    assertNotNull(session.safetySnapshotId)
    assertEquals("1.0", backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"])
    assertEquals("30000", backend.settingsStore[SettingNamespace.SYSTEM to "screen_off_timeout"])
    assertTrue(session.operations.all { it.executionResult == RestoreOperationStatus.VERIFIED })
  }

  @Test
  fun wrongConfirmationTokenIsRejected() = runTest {
    val backend = FakePrivilegedBackend()
    val snapMgr =
        SnapshotManager(
            backend,
            InMemorySnapshotRepository(),
            InMemoryHistoryRepository(),
            "1.0",
        ) { profile() }
    val snap = snapMgr.createSnapshot("S1", "", setOf(SnapshotCategory.SYSTEM_SETTINGS), emptyList(), emptyList())
    val planner = RestorePlanner(backend) { profile() }
    val plan = planner.buildPlan(snap)

    var rejected = false
    try {
      planner.consumeVerifiedPlan(plan.planId, "wrong-token")
    } catch (e: StateprintException) {
      rejected = e.code == StateprintErrorCode.VALIDATION_FAILED
    }
    assertTrue(rejected)
  }

  @Test
  fun failureOnSecondSettingTriggersCompensationRollbackOfFirstSetting() = runTest {
    val backend = FakePrivilegedBackend()
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val rstRepo = InMemoryRestoreRepository()
    val snapMgr = SnapshotManager(backend, snapRepo, histRepo, "1.0") { profile() }

    val targetSnap =
        snapMgr.createSnapshot("Clean", "", setOf(SnapshotCategory.SYSTEM_SETTINGS), emptyList(), emptyList())

    backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"] = "0.5"
    backend.settingsStore[SettingNamespace.SYSTEM to "screen_off_timeout"] = "120000"

    val planner = RestorePlanner(backend) { profile() }
    val plan = planner.buildPlan(targetSnap)
    val verifiedPlan = planner.consumeVerifiedPlan(plan.planId, plan.confirmationToken)

    // Inject verification failure on second setting
    backend.failVerifyForOperationId = "settings.system.screen_off_timeout"

    val executor = RestoreExecutor(backend, snapMgr, rstRepo, histRepo)
    val session = executor.execute(verifiedPlan)

    assertEquals(RestoreSessionStatus.COMPENSATED, session.status)
    // First setting was rolled back to 0.5
    assertEquals("0.5", backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"])
  }

  @Test
  fun concurrentModificationHaltsPriorToWrite() = runTest {
    val backend = FakePrivilegedBackend()
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val rstRepo = InMemoryRestoreRepository()
    val snapMgr = SnapshotManager(backend, snapRepo, histRepo, "1.0") { profile() }

    val targetSnap =
        snapMgr.createSnapshot("Clean", "", setOf(SnapshotCategory.SYSTEM_SETTINGS), emptyList(), emptyList())

    backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"] = "0.5"
    val planner = RestorePlanner(backend) { profile() }
    val plan = planner.buildPlan(targetSnap)
    val verifiedPlan = planner.consumeVerifiedPlan(plan.planId, plan.confirmationToken)

    // Mutate outside Stateprint after planning
    backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"] = "1.5"

    val executor = RestoreExecutor(backend, snapMgr, rstRepo, histRepo)
    val session = executor.execute(verifiedPlan)

    assertEquals(RestoreSessionStatus.FAILED, session.status)
    assertEquals(RestoreOperationStatus.CONFLICT_DETECTED, session.operations.first().executionResult)
    assertEquals("1.5", backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"])
  }

  @Test
  fun presetRestorePlanAppliesSnappyUiSafelyWithSafetySnapshot() = runTest {
    val backend = FakePrivilegedBackend()
    val snapRepo = InMemorySnapshotRepository()
    val histRepo = InMemoryHistoryRepository()
    val rstRepo = InMemoryRestoreRepository()
    val snapMgr = SnapshotManager(backend, snapRepo, histRepo, "1.0") { profile() }

    val planner = RestorePlanner(backend) { profile() }
    val plan = planner.buildPresetPlan("snappy_ui")
    val verifiedPlan = planner.consumeVerifiedPlan(plan.planId, plan.confirmationToken)

    val executor = RestoreExecutor(backend, snapMgr, rstRepo, histRepo)
    val session = executor.execute(verifiedPlan)

    assertEquals(RestoreSessionStatus.COMPLETED, session.status)
    assertNotNull(session.safetySnapshotId)
    assertEquals("0.5", backend.settingsStore[SettingNamespace.GLOBAL to "window_animation_scale"])
    assertEquals("0.5", backend.settingsStore[SettingNamespace.GLOBAL to "transition_animation_scale"])
    assertEquals("0.5", backend.settingsStore[SettingNamespace.GLOBAL to "animator_duration_scale"])
  }
}
