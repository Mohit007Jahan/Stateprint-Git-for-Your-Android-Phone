# Stateprint — Toolchain & Dependency Versions

This file strictly separates **verified environment facts** observed during Phase 0 from **target project selections** and **pending environment remediation**.

---

## 1. Verified Host Environment Facts (Observed 2026-11-28)

| Component | Observed Value | Verification Source |
| :--- | :--- | :--- |
| Operating System | Microsoft Windows 10 (`Win32NT 10.0.19045.0`) | `[System.Environment]::OSVersion` |
| Workspace Directory | `g:\GUB\stateprint` (contains `stateprint.txt`) | `Get-ChildItem -Force` |
| Node.js | `v22.12.0` | `node -v` |
| npm | `10.9.0` | `npm -v` |
| pnpm | Installed (`C:\Users\MOHIT JAHAN\AppData\Roaming\npm\pnpm.cmd`) | `where.exe pnpm` |
| Git | `2.47.1.windows.1` | `git --version` |
| JDK | `19.0.1+10-21` at `C:\Program Files\Java\jdk-19` | `java -version`, `Get-ChildItem` |
| `JAVA_HOME` | Unset (empty in shell) | `$env:JAVA_HOME` |
| Android SDK Root | `C:\Android\sdk` (`ANDROID_HOME` / `ANDROID_SDK_ROOT` unset, default location present) | `Test-Path C:\Android\sdk` |
| Platform-Tools (`adb`) | `36.0.0` at `C:\Android\sdk\platform-tools\adb.exe` | `sdkmanager --list_installed` |
| Emulator | `36.2.12` with AVD `pixel_33_avd` (`android-33;google_apis;x86_64`); AEHD hypervisor driver not installed (`accel: 6`) | `emulator -list-avds`, `emulator -accel-check` |
| Installed Android Platforms | `android-31`, `android-33`, `android-34`, `android-35`, plus `android-37` (installed by AGP during Phase 1 build) | `sdkmanager --list_installed` |
| Installed Build-Tools | `30.0.3`, `33.0.1`, `33.0.2`, `34.0.0`, plus `37.0.0` (installed by AGP during Phase 1 build) | `sdkmanager --list_installed` |
| Command-line Tools | `cmdline-tools;latest` (`sdkmanager.bat` present) | `Get-ChildItem` |
| NDK | `27.1.12297006` (installed by AGP during Phase 1 build) | `sdkmanager --list_installed` |
| SDK Licenses | `android-sdk-license` present | `Get-ChildItem C:\Android\sdk\licenses` |
| Physical Devices Attached | None (`adb devices -l` empty) | `adb devices -l` |
| System Memory (Host RAM) | ~4.0 GB total (~1.4 GB free during build), ~2.2 GB free virtual commit | `Win32_OperatingSystem` + `hs_err_pid10108.log` |
| Package Managers Available | `winget`, `choco` | `where.exe winget choco` |

---

## 2. Target React Native & Android Toolchain Policy

| Component | Target / Baseline | Official Rationale |
| :--- | :--- | :--- |
| React Native | `0.88.1` (`latest` stable tag verified via `npm view react-native dist-tags`) | Latest stable React Native release; New Architecture (TurboModules + Codegen) mandatory |
| `@react-native-community/template` | `0.88.1` | Authoritative template configuration for Gradle, AGP, Kotlin, Metro |
| `@react-native-community/cli` | `21.0.0` (`latest` verified via `npm view`) | Official CLI matching current RN workflow |
| Node.js Requirement | `^22.13.0 \|\| ^24.3.0 \|\| >= 26.0.0` (per `npm view react-native@0.88.1 engines`) | **Gap detected:** Host currently has `v22.12.0` (`0.0.1` minor patch below `22.13.0`). Must verify/upgrade Node or check CLI/Gradle behavior in Phase 1. |
| JDK | JDK 17 (recommended LTS) or JDK 19/21 (Gradle 9 supports Java 17–27) | `JAVA_HOME` must be explicitly configured; verify AGP 9 + Kotlin compatibility with JDK 19 or install Temurin JDK 17 if needed. |
| Android SDK (`compileSdk` / `targetSdk` / `minSdk`) | Per RN `0.88.1` template (`compileSdk` 36/37, `targetSdk` 35/36, `minSdk` 24) | Template is authoritative; install missing `platforms;android-36`/`37`, `build-tools;36/37`, and NDK via `sdkmanager` as required by template. |
| Shizuku API | `dev.rikka.shizuku:api:13.1.5` & `dev.rikka.shizuku:provider:13.1.5` | Latest stable release on Maven Central; provides `ShizukuProvider` auto-Sui init and `UserService` APIs. |

---

## 3. Planned Library Selections (Verified Against Stack Policy)

### Frontend (`package.json` — finalized in Phase 1)
- `react` & `react-native` (`0.88.1`)
- `@react-navigation/native`, `@react-navigation/bottom-tabs`, `@react-navigation/native-stack`
- `react-native-screens`, `react-native-safe-area-context`, `react-native-gesture-handler`
- `zustand` (lightweight UI state)
- `@tanstack/react-query` (async native bridge query/mutation management)

### Android Native (`android/app/build.gradle` — finalized in Phase 1/4/7)
- `dev.rikka.shizuku:api:13.1.5`
- `dev.rikka.shizuku:provider:13.1.5`
- AndroidX Room `2.7.2` (`room-runtime`, `room-ktx`, `room-testing`, KSP `com.google.devtools.ksp:2.2.0-2.0.2` matching Kotlin `2.2.0`)
- Kotlinx Coroutines (`kotlinx-coroutines-android:1.9.0`, `kotlinx-coroutines-test:1.9.0`)
- AndroidX Test (`androidx.test.ext:junit:1.2.1`, `androidx.test:runner:1.6.2`, `androidx.test:core-ktx:1.6.1`)
- Android Keystore + JCA (`AES/GCM/NoPadding`, `PBKDF2WithHmacSHA256`)
- Testing: `jest`, `@testing-library/react-native`, `junit:4.13.2`, `org.json:20240303`

---

## 4. Assumptions & Pending Environment Actions

1. **Assumed pending verification in Phase 1:** Whether `npm` / `@react-native-community/cli` enforces `node >= 22.13.0` strictly on `v22.12.0` or if Node.js needs a minor update to `22.x` (>= 22.13.0) via `winget`.
2. **Assumed pending verification in Phase 1:** Whether JDK 19 works cleanly with the RN 0.88.1 AGP/Kotlin versions or if JDK 17 LTS should be installed alongside it.
3. **Physical Pixel 6 Validation:** No physical Pixel 6 is currently connected via ADB. Automated emulator tests (`pixel_33_avd`) and JUnit/Jest tests can run locally, while physical Pixel 6 verification requires attaching the device over USB/wireless ADB.
