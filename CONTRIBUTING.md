# Contributing to Stateprint

Thank you for your interest in contributing to **Stateprint** (`dev.stateprint.android`). Because Stateprint operates with elevated Shizuku privileges (`UID 2000` shell or `UID 0` root), every change must uphold strict architectural, cryptographic, and device-safety invariants.

---

## Core Non-Negotiable Principles

1. **Verify Before Claiming:** Never mark a setting restored, snapshot complete, or capability available unless probed or read back and verified.
2. **Preserve Process Isolation:**
   - **Frontend (`src/`, `specs/`):** Strict TypeScript UI, navigation, state (`zustand`), async queries (`@tanstack/react-query`), typed bridge wrappers, and JS diagnostics capture. Never embed shell strings, SQL, or crypto keys.
   - **Native App Process (`bridge/`, `domain/`, `snapshot/`, `diff/`, `restore/`, `export/`, `security/`, `database/`):** Business logic, Room encryption/persistence, diffing, restore safety planning/compensation, and native crash ring buffer.
   - **Privileged UserService (`privileged/`):** Runs in `:privileged` via Shizuku AIDL. Must never reference Room, Keystore, React Native, or generic shell interpreters.
3. **Allowlist-First Restores:** Any new restore-capable setting **must** define explicit type normalization, safe numeric/enum bounds, optimistic concurrency checks, read-back verification, and reverse compensation behavior in [RestoreAllowlistPolicy](android/app/src/main/java/dev/stateprint/android/domain/policy/Policies.kt) and [SafeOperationRegistry](android/app/src/main/java/dev/stateprint/android/privileged/SafeOperationRegistry.kt).
4. **No Sensitive Data Collection:** Never collect passwords, tokens, `/data/data/*` contents, IMEI/IMSI, SIM IDs, serial numbers, contacts, SMS, or call logs. All diagnostics logs must run through redaction filters.
5. **Offline-First:** Do not add cloud sync, analytics SDKs, or `INTERNET` permission to release manifests (`INTERNET` belongs strictly in `src/debug/AndroidManifest.xml`).

---

## Local Development Setup

### Prerequisites
- **Node.js:** `>= 22.12` (RN `0.88.1` targets `^22.13.0`)
- **JDK:** JDK 17–21 (verified with JDK `19.0.1`)
- **Android SDK:** `compileSdk 37` / `targetSdk 36` / `minSdk 24`, NDK `27.1.12297006`, CMake `3.22.1`
- **Shizuku:** Installed on test Android device (`>= v11`, tested against API `13.1.5`)

### Commands

```powershell
# Install JS dependencies
npm install

# TypeScript & Jest checks
npm run typecheck
npx jest --ci --verbose

# Android Kotlin unit tests
$env:JAVA_HOME = "C:\Program Files\Java\jdk-19"
$env:ANDROID_HOME = "C:\Android\sdk"
cd android
.\gradlew.bat testDebugUnitTest --no-daemon --console=plain
```

For low-RAM Windows systems (4 GB RAM), use [`fast_build.ps1`](fast_build.ps1) or set:
```powershell
$env:JAVA_TOOL_OPTIONS = "-XX:+UseSerialGC -Xmx256m"
$env:CMAKE_BUILD_PARALLEL_LEVEL = "1"
```

---

## Pull Request Checklist

- [ ] `npm run typecheck` exits `0` cleanly (strict TypeScript).
- [ ] All Jest tests pass (`npx jest --ci`).
- [ ] All Kotlin JVM tests pass (`./gradlew testDebugUnitTest`) and `compileDebugAndroidTestKotlin` succeeds.
- [ ] New privileged capabilities are individually probed in `CapabilityDetector` (never inferred blindly from Shizuku connection).
- [ ] No real release keystores, `.apk` artifacts, or `.spexport` test dumps are committed.
- [ ] Documentation (`docs/`, `IMPLEMENTATION_PLAN.md`, `CAPABILITY_MATRIX.md`) reflects any behavior or schema change.
