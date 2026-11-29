# Stateprint — Capability Matrix

> **Important:** Stateprint **never** hardcodes or assumes capability availability from Shizuku connection status alone. Every operation is individually evaluated by [`CapabilityDetector`](android/app/src/main/java/dev/stateprint/android/privileged/CapabilityDetector.kt) against live execution UID, Android API level, read probes, and policy allowlists.

---

## 1. Execution Identities

| Identity | UID | Source |
| :--- | :--- | :--- |
| `NORMAL_APP` | App UID (`>= 10000`) | Unprivileged Android application process (`QUERY_ALL_PACKAGES` & `ContentResolver` reads) |
| `SHELL` | `2000` | Shizuku started via ADB / Wireless Debugging (`:privileged` UserService) |
| `ROOT` | `0` | Shizuku / Sui started with root privileges |
| `UNSUPPORTED` | N/A | Unavailable on current OS/identity/OEM or intentionally blocked by policy |

---

## 2. Implemented Capability Registry (`RestoreAllowlistPolicy` & `CapabilityDetector`)

| Category | Capability ID | Name | Read Identity | Write / Restore Identity | Risk Level | MVP Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| System Settings | `settings.global.window_animation_scale` | Window animation scale (`0.0`–`10.0`) | `NORMAL_APP` / `SHELL` | `SHELL` / `ROOT` | `LOW` | Read + Allowlisted Restore |
| System Settings | `settings.global.transition_animation_scale` | Transition animation scale (`0.0`–`10.0`) | `NORMAL_APP` / `SHELL` | `SHELL` / `ROOT` | `LOW` | Read + Allowlisted Restore |
| System Settings | `settings.global.animator_duration_scale` | Animator duration scale (`0.0`–`10.0`) | `NORMAL_APP` / `SHELL` | `SHELL` / `ROOT` | `LOW` | Read + Allowlisted Restore |
| System Settings | `settings.system.screen_off_timeout` | Screen timeout (`5000`–`1800000` ms) | `NORMAL_APP` / `SHELL` | `SHELL` / `ROOT` | `LOW` | Read + Allowlisted Restore |
| System Settings | `settings.system.font_scale` | Font scale (`0.5`–`2.0`) | `NORMAL_APP` / `SHELL` | `SHELL` / `ROOT` | `LOW` | Read + Allowlisted Restore |
| System Settings | `settings.system.screen_brightness_mode` | Brightness mode (`0` / `1`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.system.screen_brightness` | Screen brightness (`1`–`255`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.system.accelerometer_rotation` | Auto-rotate screen (`0` / `1`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.system.haptic_feedback_enabled` | Touch vibration feedback (`0` / `1`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.system.sound_effects_enabled` | Touch sound effects (`0` / `1`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.global.stay_on_while_plugged_in` | Stay awake while charging (`0`–`15`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.system.peak_refresh_rate` | Peak refresh rate (`30`–`240` Hz) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.system.min_refresh_rate` | Minimum refresh rate (`1`–`240` Hz) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.secure.night_display_activated` | Night Light active (`0` / `1`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.global.private_dns_mode` | Private DNS mode (`off` / `opportunistic` / `hostname`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| System Settings | `settings.system.show_touches` | Show taps overlay (`0` / `1`) | `NORMAL_APP` / `SHELL` | Disabled in MVP | `MODERATE` | Read-only (probed) |
| Applications | `packages.inventory.read` | Installed Package Inventory + Dangerous Permissions | `NORMAL_APP` (`QUERY_ALL_PACKAGES`) | Read-only | `SAFE_READ` | Implemented (paginated + cached) |
| Applications | `packages.state.disable_or_uninstall` | Disable / Uninstall Packages | `UNSUPPORTED` | `BLOCKED` | `BLOCKED` | Permanently blocked in MVP |
| AppOps | `appops.inspect.read` | AppOps Inspection (`cmd appops get`) | `SHELL` / `ROOT` | Read-only | `SAFE_READ` | Implemented in `:privileged` |
| AppOps | `appops.modify` | Modify AppOps Modes | `UNSUPPORTED` | `BLOCKED` | `BLOCKED` | Permanently blocked in MVP |
| Private Data | `appdata.private.inspect` | Private Application Data (`/data/data/*`) | `UNSUPPORTED` | `BLOCKED` | `BLOCKED` | Permanently blocked |

---

## 3. Verification Status Log

| Environment | OS / Platform | Execution Mode | Status |
| :--- | :--- | :--- | :--- |
| Jest + RN Testing Library (Host) | Node `v22.12.0` / RN `0.88.1` | Mocked Native Bridge | **Passed** (`4/4` suites, `9/9` tests) |
| Kotlin JUnit + Coroutines (Host) | JDK `19.0.1` / AGP / Room `2.7.2` | `FakePrivilegedBackend` + In-Memory Repos | **Passed** (`6/6` suites, `27/27` tests) |
| `pixel_33_avd` Emulator | Android 13 (x86_64) | Blocked by host missing AEHD (`accel: 6`) | Not executed on host |
| Physical Google Pixel 6 | Android (user device) | Shizuku UID `2000` (`SHELL`) verified; re-verify Snapshot Keystore & Problem Log on updated APK | User device testing |
