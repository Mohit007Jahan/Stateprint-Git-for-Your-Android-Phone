# Stateprint — Known Limitations & Scope Boundaries

## 1. Android & Shizuku Limitations
- **Shizuku != Root:** Standard Shizuku via ADB/Wireless Debugging runs as UID `2000` (`SHELL`). Privileged operations unavailable to shell remain marked `UNSUPPORTED` or `READ-ONLY` by `CapabilityDetector`.
- **Reboot Persistence:** Non-root Shizuku started via Wireless Debugging stops on reboot and must be started manually by the user. Stateprint cannot start Shizuku automatically.
- **No Universal Change Stream:** Android does not provide ordinary apps an unrestricted real-time change stream for all settings. Stateprint captures explicit user-initiated snapshots and compares explicitly.

## 2. MVP Functional Boundaries
- **Restore Scope:** Only the 5 verified allowlisted settings (`window_animation_scale`, `transition_animation_scale`, `animator_duration_scale`, `screen_off_timeout`, `font_scale`) are restore-eligible in MVP. Brightness settings remain optional/disabled until OEM-verified.
- **Packages & AppOps:** Package inventory and AppOps are strictly read-only in MVP. Disabling, uninstalling, clearing app data, or modifying AppOps/runtime permissions are blocked.
- **Package Visibility:** Declares `QUERY_ALL_PACKAGES` to inspect the current user's full application inventory; Google Play Store policy requires a prominent core-functionality declaration if published to Play.
- **Multi-User / Work Profiles:** MVP package inspection is scoped to the current Android user/profile.

## 3. Host Environment Limitations Observed During Build
- Host Windows machine (`4.0 GB` RAM) lacks AEHD hypervisor acceleration (`emulator -accel-check` -> `accel: 6`) and had no physical Pixel 6 attached during development. Therefore all automated tests ran via Jest and Kotlin JVM unit tests with `FakePrivilegedBackend`, while physical Pixel 6 + live Shizuku testing awaits device attachment.
- Gradle/CMake builds on 4 GB Windows hosts require `org.gradle.workers.max=1`, `kotlin.compiler.execution.strategy=in-process`, `JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -Xmx256m"`, and `CMAKE_BUILD_PARALLEL_LEVEL=1`.
