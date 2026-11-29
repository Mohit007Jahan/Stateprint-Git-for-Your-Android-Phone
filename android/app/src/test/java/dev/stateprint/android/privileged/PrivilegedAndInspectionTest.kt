package dev.stateprint.android.privileged

import dev.stateprint.android.domain.model.AppOpMode
import dev.stateprint.android.domain.model.CaptureStatus
import dev.stateprint.android.domain.model.ExecutionIdentity
import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.StateprintException
import dev.stateprint.android.shizuku.PrivilegeInspector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivilegedAndInspectionTest {

  @Test
  fun safeOperationRegistryBuildsExactArgArraysWithoutShell() {
    val (spec, args) =
        SafeOperationRegistry.buildWriteSettingArgs(
            "settings.global.window_animation_scale",
            "0.5x",
        )
    assertEquals("window_animation_scale", spec.key)
    assertEquals(listOf("settings", "put", "global", "window_animation_scale", "0.5"), args)
  }

  @Test(expected = StateprintException::class)
  fun safeOperationRegistryRejectsNonAllowlistedKey() {
    SafeOperationRegistry.buildReadSettingArgs(SettingNamespace.SECURE, "android_id")
  }

  @Test(expected = StateprintException::class)
  fun safeOperationRegistryRejectsOptionalDisabledMvpSetting() {
    SafeOperationRegistry.buildWriteSettingArgs("settings.system.screen_brightness", "120")
  }

  @Test
  fun appOpsParserNormalizesModesAndRetainsRawValues() {
    val sample =
        """
        Uid mode: COARSE_LOCATION: ignore
        POST_NOTIFICATION: allow; time=+5m ago
        RUN_IN_BACKGROUND: default
        CAMERA: deny
        FINE_LOCATION: foreground
        CUSTOM_OP: weird_mode
        """.trimIndent()
    val records = AppOpsBackend.parseAppOpsOutput("org.example.notes", sample, 12345L)
    assertEquals(5, records.size)
    assertEquals(AppOpMode.ALLOWED, records[0].mode)
    assertEquals("allow", records[0].rawMode)
    assertEquals(CaptureStatus.CAPTURED, records[0].captureStatus)
    assertEquals(AppOpMode.DEFAULT, records[1].mode)
    assertEquals(AppOpMode.DENIED, records[2].mode)
    assertEquals(AppOpMode.FOREGROUND, records[3].mode)
    assertEquals(AppOpMode.UNKNOWN, records[4].mode)
  }

  @Test
  fun appOpsParserHandlesEmptyOutput() {
    assertTrue(
        AppOpsBackend.parseAppOpsOutput("org.example.notes", "No operations.", 1L).isEmpty()
    )
  }

  @Test
  fun privilegeInspectorDistinguishesShellRootAndApp() {
    assertEquals(ExecutionIdentity.ROOT, PrivilegeInspector.classifyUid(0))
    assertEquals(ExecutionIdentity.SHELL, PrivilegeInspector.classifyUid(2000))
    assertEquals(ExecutionIdentity.NORMAL_APP, PrivilegeInspector.classifyUid(10199))
  }
}
