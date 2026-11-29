package dev.stateprint.android.domain

import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.StateprintErrorCode
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.domain.policy.ProtectedPackagePolicy
import dev.stateprint.android.domain.policy.RestoreAllowlistPolicy
import dev.stateprint.android.domain.validation.DomainValidators
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainArchitectureTest {

  @Test
  fun allowlistNormalizesAnimationScaleFloatsAndRejectsOutOfRange() {
    val spec = RestoreAllowlistPolicy.findById("settings.global.window_animation_scale")!!
    assertEquals("0.5", RestoreAllowlistPolicy.normalizeAndValidate(spec, "0.5x"))
    assertEquals("1.0", RestoreAllowlistPolicy.normalizeAndValidate(spec, "1"))
    assertEquals("0.0", RestoreAllowlistPolicy.normalizeAndValidate(spec, "0"))
    assertNull(RestoreAllowlistPolicy.normalizeAndValidate(spec, "-0.5"))
    assertNull(RestoreAllowlistPolicy.normalizeAndValidate(spec, "99.0"))
    assertNull(RestoreAllowlistPolicy.normalizeAndValidate(spec, "null"))
  }

  @Test
  fun allowlistValidatesScreenTimeoutBounds() {
    val spec = RestoreAllowlistPolicy.findById("settings.system.screen_off_timeout")!!
    assertEquals("30000", RestoreAllowlistPolicy.normalizeAndValidate(spec, "30000"))
    assertNull(RestoreAllowlistPolicy.normalizeAndValidate(spec, "100"))
    assertNull(RestoreAllowlistPolicy.normalizeAndValidate(spec, "99999999"))
  }

  @Test
  fun protectedPackagePolicyProtectsCoreComponentsAndAllowsUserApps() {
    assertTrue(ProtectedPackagePolicy.assess("com.android.systemui", true).protectedPackage)
    assertTrue(ProtectedPackagePolicy.assess("dev.stateprint.android", false).protectedPackage)
    assertTrue(
        ProtectedPackagePolicy.assess("com.oem.launcher", true, isDefaultLauncher = true)
            .protectedPackage
    )
    assertFalse(ProtectedPackagePolicy.assess("org.example.notes", false).protectedPackage)
  }

  @Test(expected = StateprintException::class)
  fun packageValidatorRejectsShellInjectionCharacters() {
    DomainValidators.validatePackageName("com.example.app; rm -rf /")
  }

  @Test
  fun fakePrivilegedBackendAppliesAndVerifiesAllowlistedSetting() = runTest {
    val backend = FakePrivilegedBackend()
    val applyOutcome =
        backend.applyAllowedSetting(
            operationId = "settings.global.window_animation_scale",
            value = "0.5",
            expectedCurrentValue = "1.0",
        )
    assertTrue(applyOutcome.success)
    assertEquals("0.5", backend.readSettingValue(SettingNamespace.GLOBAL, "window_animation_scale"))
    val verifyOutcome =
        backend.verifyOperation("settings.global.window_animation_scale", "0.5")
    assertTrue(verifyOutcome.success)
  }

  @Test
  fun fakePrivilegedBackendDetectsConcurrentModification() = runTest {
    val backend =
        FakePrivilegedBackend(
            simulateConcurrentChangeForId = "settings.global.window_animation_scale"
        )
    val outcome =
        backend.applyAllowedSetting(
            operationId = "settings.global.window_animation_scale",
            value = "0.5",
            expectedCurrentValue = "1.0",
        )
    assertFalse(outcome.success)
    assertEquals(StateprintErrorCode.CONCURRENT_MODIFICATION.name, outcome.errorCode)
  }
}
