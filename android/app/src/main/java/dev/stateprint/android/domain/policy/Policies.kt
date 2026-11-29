package dev.stateprint.android.domain.policy

import dev.stateprint.android.domain.model.SettingNamespace
import dev.stateprint.android.domain.model.SettingValueType
import java.math.BigDecimal
import java.util.Locale

data class AllowlistedSettingSpec(
    val id: String,
    val label: String,
    val namespace: SettingNamespace,
    val key: String,
    val valueType: SettingValueType,
    val unit: String,
    val minApi: Int,
    val maxApi: Int? = null,
    val defaultInterpretation: String,
    val restoreEnabledInMvp: Boolean,
    val optionalVerifyRequired: Boolean = false,
    val minNumeric: Double? = null,
    val maxNumeric: Double? = null,
    val allowedEnumValues: Set<String>? = null,
)

/**
 * Single authoritative allowlist for system settings inspection and safe restoration.
 * Never accept arbitrary Settings keys or values outside this registry.
 */
object RestoreAllowlistPolicy {
  val specs: List<AllowlistedSettingSpec> =
      listOf(
          AllowlistedSettingSpec(
              id = "settings.global.window_animation_scale",
              label = "Window animation scale",
              namespace = SettingNamespace.GLOBAL,
              key = "window_animation_scale",
              valueType = SettingValueType.FLOAT,
              unit = "scale",
              minApi = 24,
              defaultInterpretation = "1.0",
              restoreEnabledInMvp = true,
              minNumeric = 0.0,
              maxNumeric = 10.0,
          ),
          AllowlistedSettingSpec(
              id = "settings.global.transition_animation_scale",
              label = "Transition animation scale",
              namespace = SettingNamespace.GLOBAL,
              key = "transition_animation_scale",
              valueType = SettingValueType.FLOAT,
              unit = "scale",
              minApi = 24,
              defaultInterpretation = "1.0",
              restoreEnabledInMvp = true,
              minNumeric = 0.0,
              maxNumeric = 10.0,
          ),
          AllowlistedSettingSpec(
              id = "settings.global.animator_duration_scale",
              label = "Animator duration scale",
              namespace = SettingNamespace.GLOBAL,
              key = "animator_duration_scale",
              valueType = SettingValueType.FLOAT,
              unit = "scale",
              minApi = 24,
              defaultInterpretation = "1.0",
              restoreEnabledInMvp = true,
              minNumeric = 0.0,
              maxNumeric = 10.0,
          ),
          AllowlistedSettingSpec(
              id = "settings.system.screen_off_timeout",
              label = "Screen timeout",
              namespace = SettingNamespace.SYSTEM,
              key = "screen_off_timeout",
              valueType = SettingValueType.INTEGER,
              unit = "ms",
              minApi = 24,
              defaultInterpretation = "30000",
              restoreEnabledInMvp = true,
              minNumeric = 5000.0,
              maxNumeric = 1_800_000.0,
          ),
          AllowlistedSettingSpec(
              id = "settings.system.font_scale",
              label = "Font scale",
              namespace = SettingNamespace.SYSTEM,
              key = "font_scale",
              valueType = SettingValueType.FLOAT,
              unit = "scale",
              minApi = 24,
              defaultInterpretation = "1.0",
              restoreEnabledInMvp = true,
              minNumeric = 0.5,
              maxNumeric = 2.0,
          ),
          AllowlistedSettingSpec(
              id = "settings.system.screen_brightness_mode",
              label = "Brightness mode",
              namespace = SettingNamespace.SYSTEM,
              key = "screen_brightness_mode",
              valueType = SettingValueType.INTEGER,
              unit = "mode",
              minApi = 24,
              defaultInterpretation = "0",
              restoreEnabledInMvp = false,
              optionalVerifyRequired = true,
              allowedEnumValues = setOf("0", "1"),
          ),
          AllowlistedSettingSpec(
              id = "settings.system.screen_brightness",
              label = "Screen brightness",
              namespace = SettingNamespace.SYSTEM,
              key = "screen_brightness",
              valueType = SettingValueType.INTEGER,
              unit = "level",
              minApi = 24,
              defaultInterpretation = "128",
              restoreEnabledInMvp = false,
              optionalVerifyRequired = true,
              minNumeric = 1.0,
              maxNumeric = 255.0,
          ),
          AllowlistedSettingSpec(
              id = "settings.system.accelerometer_rotation",
              label = "Auto-rotate screen",
              namespace = SettingNamespace.SYSTEM,
              key = "accelerometer_rotation",
              valueType = SettingValueType.INTEGER,
              unit = "flag",
              minApi = 24,
              defaultInterpretation = "0",
              restoreEnabledInMvp = false,
              allowedEnumValues = setOf("0", "1"),
          ),
          AllowlistedSettingSpec(
              id = "settings.system.haptic_feedback_enabled",
              label = "Touch vibration feedback",
              namespace = SettingNamespace.SYSTEM,
              key = "haptic_feedback_enabled",
              valueType = SettingValueType.INTEGER,
              unit = "flag",
              minApi = 24,
              defaultInterpretation = "1",
              restoreEnabledInMvp = false,
              allowedEnumValues = setOf("0", "1"),
          ),
          AllowlistedSettingSpec(
              id = "settings.system.sound_effects_enabled",
              label = "Touch sound effects",
              namespace = SettingNamespace.SYSTEM,
              key = "sound_effects_enabled",
              valueType = SettingValueType.INTEGER,
              unit = "flag",
              minApi = 24,
              defaultInterpretation = "0",
              restoreEnabledInMvp = false,
              allowedEnumValues = setOf("0", "1"),
          ),
          AllowlistedSettingSpec(
              id = "settings.global.stay_on_while_plugged_in",
              label = "Stay awake while charging",
              namespace = SettingNamespace.GLOBAL,
              key = "stay_on_while_plugged_in",
              valueType = SettingValueType.INTEGER,
              unit = "mask",
              minApi = 24,
              defaultInterpretation = "0",
              restoreEnabledInMvp = false,
              minNumeric = 0.0,
              maxNumeric = 15.0,
          ),
      )

  private val byId = specs.associateBy { it.id }

  fun findById(id: String): AllowlistedSettingSpec? = byId[id]

  fun findByNamespaceAndKey(namespace: SettingNamespace, key: String): AllowlistedSettingSpec? =
      specs.firstOrNull { it.namespace == namespace && it.key == key }

  /**
   * Normalizes raw Android settings values into canonical deterministic strings
   * (e.g., "0.50" or ".5" -> "0.5", "1" -> "1.0" for floats) and validates bounds.
   * Returns null if invalid or out of allowed bounds.
   */
  fun normalizeAndValidate(spec: AllowlistedSettingSpec, rawValue: String?): String? {
    val trimmed = rawValue?.trim() ?: return null
    if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null

    return when (spec.valueType) {
      SettingValueType.FLOAT -> {
        val cleaned = trimmed.removeSuffix("x").removeSuffix("X").trim()
        val num = cleaned.toDoubleOrNull() ?: return null
        if (!num.isFinite()) return null
        if (spec.minNumeric != null && num < spec.minNumeric) return null
        if (spec.maxNumeric != null && num > spec.maxNumeric) return null
        val bd = BigDecimal.valueOf(num).stripTrailingZeros()
        if (bd.scale() <= 0) String.format(Locale.US, "%.1f", num) else bd.toPlainString()
      }
      SettingValueType.INTEGER -> {
        val num = trimmed.toLongOrNull() ?: return null
        if (spec.allowedEnumValues != null && num.toString() !in spec.allowedEnumValues) {
          return null
        }
        if (spec.minNumeric != null && num < spec.minNumeric.toLong()) return null
        if (spec.maxNumeric != null && num > spec.maxNumeric.toLong()) return null
        num.toString()
      }
      SettingValueType.BOOLEAN -> {
        when (trimmed.lowercase(Locale.US)) {
          "1", "true" -> "true"
          "0", "false" -> "false"
          else -> null
        }
      }
      SettingValueType.STRING -> {
        if (spec.allowedEnumValues != null && trimmed !in spec.allowedEnumValues) null
        else trimmed
      }
    }
  }
}

data class ProtectedPackageAssessment(
    val protectedPackage: Boolean,
    val reason: String?,
)

/**
 * Conservative protection policy preventing accidental future modifications to essential
 * Android components across AOSP, Pixel, Samsung, and other OEM distributions.
 */
object ProtectedPackagePolicy {
  private val criticalExactPackages =
      setOf(
          "android",
          "com.android.systemui",
          "com.android.settings",
          "com.android.phone",
          "com.android.providers.telephony",
          "com.android.providers.settings",
          "com.android.permissioncontroller",
          "com.google.android.permissioncontroller",
          "com.android.packageinstaller",
          "com.google.android.packageinstaller",
          "com.android.shell",
          "com.android.keychain",
          "com.android.se",
          "com.android.inputmethod.latin",
          "com.google.android.inputmethod.latin",
          "com.google.android.apps.nexuslauncher",
          "com.android.launcher3",
          "dev.stateprint.android",
          "moe.shizuku.privileged.api",
      )

  private val criticalPrefixes =
      listOf(
          "com.android.internal.",
          "com.android.server.",
          "com.google.android.gms",
          "com.google.android.gsf",
      )

  fun assess(
      packageName: String,
      isSystemApp: Boolean,
      isDefaultLauncher: Boolean = false,
      isActiveInputMethod: Boolean = false,
      isActiveAccessibilityService: Boolean = false,
      hasCoreRole: Boolean = false,
  ): ProtectedPackageAssessment {
    if (packageName == "dev.stateprint.android") {
      return ProtectedPackageAssessment(true, "Stateprint self-protection")
    }
    if (packageName == "moe.shizuku.privileged.api") {
      return ProtectedPackageAssessment(true, "Shizuku privileged bridge")
    }
    if (packageName in criticalExactPackages) {
      return ProtectedPackageAssessment(true, "Critical Android system component")
    }
    if (isDefaultLauncher) {
      return ProtectedPackageAssessment(true, "Current default launcher")
    }
    if (isActiveInputMethod) {
      return ProtectedPackageAssessment(true, "Active input method")
    }
    if (isActiveAccessibilityService) {
      return ProtectedPackageAssessment(true, "Active accessibility service")
    }
    if (hasCoreRole) {
      return ProtectedPackageAssessment(true, "Holds critical system/telephony role")
    }
    if (isSystemApp && criticalPrefixes.any { packageName.startsWith(it) }) {
      return ProtectedPackageAssessment(true, "Core privileged system infrastructure")
    }
    return ProtectedPackageAssessment(false, null)
  }
}
