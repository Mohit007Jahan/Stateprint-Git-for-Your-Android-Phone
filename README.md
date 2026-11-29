# Stateprint — Git for Your Android Phone

> **Local-first, offline-first, verifiable configuration versioning for Android — powered by React Native `0.88.1`, Kotlin, Room + Android Keystore (`AES-256-GCM`), and Shizuku.**

**Application ID:** `dev.stateprint.android` · **Min SDK:** Android 7.0 (`API 24`) · **Target SDK:** Android 16 (`API 36`) · **License:** MIT

---

## Core Philosophy

**Never claim device state was captured, modified, restored, or verified unless the operation actually executed and its result was checked.**

Stateprint treats your phone's inspectable system settings, current-user application inventory, and read-only AppOps like versioned commits:
- Every snapshot is **canonicalized**, **SHA-256 hashed**, **AES-256-GCM encrypted** via Android Keystore, and stored in **Room SQLite** with explicit **parent-child commit lineage**.
- Restores execute through a **strict verified allowlist** (`window_animation_scale`, `transition_animation_scale`, `animator_duration_scale`, `screen_off_timeout`, `font_scale`) with a **mandatory pre-restore safety snapshot**, **optimistic concurrency checks**, **read-back verification**, and **reverse compensation rollback**.
- **Zero cloud backend, zero analytics, zero ads, zero arbitrary shell execution.**

---

## Key Features

### 1. Shizuku Privileged Bridge (14-State Machine + Isolated `:privileged` UserService)
- Integrates `dev.rikka.shizuku:api:13.1.5` & `provider:13.1.5` (`ShizukuProvider`) with Sui detection (`Sui.isSui()`).
- Explicitly classifies execution identity:
  - `ROOT` (`UID 0`)
  - `SHELL` (`UID 2000` — Shizuku via ADB / Wireless Debugging)
  - `NORMAL_APP` (`UID >= 10000`)
- Never assumes Shizuku `SHELL (2000)` has root privileges; [CapabilityDetector](android/app/src/main/java/dev/stateprint/android/privileged/CapabilityDetector.kt) individually probes every capability against live UID, API level, and real device reads.
- Runs privileged operations inside a dedicated `:privileged` process ([StateprintUserService](android/app/src/main/java/dev/stateprint/android/privileged/StateprintUserService.kt)) over narrow explicit AIDL ([IStateprintUserService.aidl](android/app/src/main/aidl/dev/stateprint/android/privileged/IStateprintUserService.aidl)) using strict `ProcessBuilder` argument arrays ([SafeOperationRegistry](android/app/src/main/java/dev/stateprint/android/privileged/SafeOperationRegistry.kt)) — **never `sh -c`**.

### 2. Encrypted Snapshots & Lineage
- Captures three independent categories with explicit per-category coverage statuses (`CAPTURED`, `UNAVAILABLE`, `UNSUPPORTED`, `FAILED`, `NOT_SELECTED`):
  - **Allowlisted System Settings** (animation scales, screen timeout, font scale, plus read-only brightness/rotation/haptics/touch-sound inspection).
  - **Installed Package Inventory** (paginated, cached current-user packages including disabled components and `ProtectedPackagePolicy` assessment).
  - **Read-Only AppOps** (`cmd appops get <pkg>` inside UID `2000` / `0`).
- Canonical JSON sorting guarantees two identical normalized configurations produce bit-identical SHA-256 hashes ([SnapshotSerializer](android/app/src/main/java/dev/stateprint/android/snapshot/SnapshotSerializer.kt)).
- Encrypted with a 256-bit Android Keystore master key (`AES/GCM/NoPadding`, hardware-generated random 96-bit IV per encryption via [SnapshotCipher](android/app/src/main/java/dev/stateprint/android/security/SnapshotCipher.kt)) inside an 8-entity versioned Room database ([StateprintDatabase](android/app/src/main/java/dev/stateprint/android/database/StateprintDatabase.kt)).
- `android:allowBackup="false"` with explicit backup & data extraction rules excluding databases and `shared_prefs`.

### 3. Deterministic Typed Diff Engine, Live Phone Diff & Markdown Export
- [DiffEngine](android/app/src/main/java/dev/stateprint/android/diff/DiffEngine.kt) & [DiffClassifier](android/app/src/main/java/dev/stateprint/android/diff/DiffClassifier.kt) classify every record deterministically:
  `ADDED` · `REMOVED` · `MODIFIED` · `UNCHANGED` · `UNSUPPORTED` · `UNKNOWN` · `NOT_CAPTURED`.
- Supports **Snapshot A vs. Snapshot B** AND **Live Phone (`git status`)** comparison (`Snapshot A ↔ Current Device`), **Cherry-Pick Revert to Baseline** for modified allowlisted settings, dangerous runtime permission drift tracking, and 1-tap **Share Markdown Changelog** export.

### 4. Safe Allowlisted Restore Engine, Curated Presets & Commit Maintenance
1. **Plan & One-Time Token:** [RestorePlanner](android/app/src/main/java/dev/stateprint/android/restore/RestorePlanner.kt) checks compatibility and live device state, generating a single-use `(planId, confirmationToken)` preview for both snapshot restores and curated presets (`Snappy UI 0.5x`, `Balanced Stock Defaults`, `Comfortable Reading`).
2. **Pre-Restore Safety Checkpoint:** [RestoreExecutor](android/app/src/main/java/dev/stateprint/android/restore/RestoreExecutor.kt) captures an encrypted `SYSTEM_SETTINGS` safety snapshot first — aborting before touching any setting if the checkpoint fails or is incomplete.
3. **Optimistic Concurrency Guard:** Re-reads live normalized setting values immediately prior to writing (`__UNSET__` sentinel aware), aborting with `CONCURRENT_MODIFICATION` if changed externally.
4. **Sequential Write + Read-Back Verification:** [RestoreVerifier](android/app/src/main/java/dev/stateprint/android/restore/RestoreVerifier.kt) verifies every write immediately after applying it.
5. **Compensation Rollback, Recovery & Safety Pruning:** On mid-session failure, [CompensationManager](android/app/src/main/java/dev/stateprint/android/restore/CompensationManager.kt) rolls back previously applied operations in reverse order. Binder drops persist `RECOVERY_REQUIRED`. Older pre-restore safety snapshots can be safely pruned (keeping the newest 3) while preserving all user snapshots and child lineage.

### 5. Password-Encrypted Portable Archives (`.spexport`)
- Exports/imports via Android Storage Access Framework (`ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`) without raw storage permissions.
- Uses **PBKDF2-HMAC-SHA256** + **AES-256-GCM** ([ExportCipher](android/app/src/main/java/dev/stateprint/android/security/ExportCipher.kt)) packaging `manifest.json`, `encrypted-payload.bin`, and `integrity.json`.
- [ArchiveValidator](android/app/src/main/java/dev/stateprint/android/export/ArchiveValidator.kt) guards against oversized archives, zip bombs, path traversal (`../`), invalid schemas, and tampered checksums. Passwords are never persisted.
- Importing saves locally **without modifying any device settings**.

### 6. Problem Log, Biometric Lock, User Guide & OS Drift Detection
- [NativeDiagnosticsLog](android/app/src/main/java/dev/stateprint/android/bridge/NativeDiagnosticsLog.kt) + [diagnosticsRecorder.ts](src/services/diagnosticsRecorder.ts) capture native/JS errors and crashes locally with automatic password/token redaction and 1-tap `Share / Copy Full Problem Report`.
- Optional **Biometric / Device Credential App Lock** (`androidx.biometric:1.1.0`) protects app unlock when enabled in Settings.
- Built-in **9-Chapter Searchable User Guide** ([UserGuideScreen.tsx](src/features/guide/UserGuideScreen.tsx)) walks through setup, Shizuku UID 2000/0, snapshots, Live Diff, Restores, Presets, Exports, and Troubleshooting.
- Automatic **OS Build Drift Banner** alerts you when Android version/patch changes relative to your latest snapshot, alongside **Silent Shizuku Auto-Connect** on resume/launch.

---

## System Architecture

```text
+-----------------------------------------------------------------------+
|                   NORMAL APP PROCESS (dev.stateprint.android)         |
|                                                                       |
|  React Native 0.88.1 UI (Strict TypeScript, Navigation, Zustand,      |
|  TanStack Query, DeviceEventEmitter, Problem Recorder)                |
|        |                                                              |
|        v  Typed TurboModule Codegen (specs/NativeStateprint.ts)       |
|  NativeStateprintModule + NativeDiagnosticsLog                        |
|        |                                                              |
|        +-- Engines: SnapshotManager, DiffEngine, RestoreExecutor,     |
|        |            ExportManager, ImportManager, SensitiveDataFilter |
|        +-- Storage: Room (8 entities) + Android Keystore AES-256-GCM  |
|        +-- Bridge:  ShizukuManager (14-state machine)                 |
+------------------------------------+----------------------------------+
                                     | Binder IPC (IStateprintUserService.aidl)
+------------------------------------v----------------------------------+
|             ISOLATED PRIVILEGED PROCESS (:privileged)                 |
|             Execution Identity: UID 2000 (SHELL) or UID 0 (ROOT)      |
|                                                                       |
|  StateprintUserService -> PrivilegedServiceController                 |
|    - CapabilityDetector                                               |
|    - SystemSettingsBackend (Strict Allowlist Only)                    |
|    - PackageInspectionBackend / AppOpsBackend (Read-Only)             |
|    - SafeOperationRegistry + SafeCommandExecutor (ProcessBuilder)     |
|  (Zero Room DB, Zero Keystore, Zero UI, Zero arbitrary shell)         |
+-----------------------------------------------------------------------+
```

See all architecture specifications in [`docs/`](docs/):
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — Layer boundaries and dependency rules
- [`docs/SECURITY.md`](docs/SECURITY.md) — Threat model, cryptography, and exclusion rules
- [`docs/SHIZUKU.md`](docs/SHIZUKU.md) — 14-state machine, AIDL contract, and Sui support
- [`docs/SNAPSHOT_SCHEMA.md`](docs/SNAPSHOT_SCHEMA.md) — Canonical serialization and lineage rules
- [`docs/RESTORE_ENGINE.md`](docs/RESTORE_ENGINE.md) — Allowlist, safety snapshot, concurrency, and rollback
- [`CAPABILITY_MATRIX.md`](CAPABILITY_MATRIX.md) — Per-operation capability table
- [`docs/TESTING.md`](docs/TESTING.md) — Automated Jest/JUnit suites and device test protocol
- [`docs/LIMITATIONS.md`](docs/LIMITATIONS.md) — Android, Shizuku, and MVP scope boundaries

---

## Repository Layout

```text
stateprint/
├── .github/
│   ├── ISSUE_TEMPLATE/         # Bug report (with In-App Problem Report section) & Feature template
│   ├── pull_request_template.md
│   └── workflows/ci.yml        # GitHub Actions CI (TS + Jest + Gradle Kotlin tests)
├── specs/
│   └── NativeStateprint.ts     # TurboModule TypeScript Codegen interface
├── src/
│   ├── app/                    # AppRoot, live bridge sync, RootNavigator + vector tab glyphs
│   ├── components/             # Theme-aware UI kit, BrandLogo, safe-area ScreenContainer, ErrorBoundary
│   ├── constants/              # 20 canonical StateprintErrorCode mappings
│   ├── features/               # Screens A–P (Onboarding, Dashboard, Connection, Snapshot, History,
│   │                           #   Compare, Restore, Device/Capabilities, AppOps, Export/Import, Diagnostics)
│   ├── hooks/                  # React Query hooks & queryKeys
│   ├── services/               # Typed bridge, Bridgeless DeviceEventEmitter, diagnosticsRecorder
│   ├── stores/                 # Zustand UI state synced with Android SharedPreferences
│   └── theme/                  # Light/Dark executive design tokens & theme resolver
├── android/
│   └── app/src/
│       ├── main/aidl/          # IStateprintUserService.aidl
│       ├── main/java/dev/stateprint/android/
│       │   ├── bridge/         # NativeStateprintModule, Package, EventEmitter, NativeDiagnosticsLog
│       │   ├── data/           # RoomRepositories
│       │   ├── database/       # StateprintDatabase (Room 2.7.2), 8 Entities, DAOs, Migrations
│       │   ├── diff/           # DiffEngine, DiffClassifier
│       │   ├── domain/         # Pure Kotlin domain models, policies, validators, repository interfaces
│       │   ├── export/         # ArchiveValidator, ExportManager, ImportManager
│       │   ├── privileged/     # StateprintUserService, CapabilityDetector, SafeOperationRegistry, backends
│       │   ├── restore/        # RestorePlanner, RestoreExecutor, RestoreVerifier, CompensationManager
│       │   ├── security/       # KeystoreManager, SnapshotCipher, ExportCipher, SensitiveDataFilter
│       │   ├── shizuku/        # ShizukuManager, BinderManager, PermissionManager, UserServiceConnector
│       │   └── snapshot/       # SnapshotManager, Collector, Hasher, Serializer, Validator
│       ├── test/               # 6 Kotlin JUnit test suites (25 tests) + FakePrivilegedBackend
│       └── androidTest/        # Room persistence instrumentation tests (StateprintDatabaseTest)
├── tests/frontend/             # Jest tests for bridge error mapping, screens, compare & restore
├── __tests__/                  # App startup & navigation integration test
├── fast_build.ps1              # Low-RAM Windows Gradle/CMake build helper script
├── IMPLEMENTATION_PLAN.md      # 13-phase build checklist & gates
├── TOOLCHAIN_VERSIONS.md       # Exact SDK, JDK, RN, NDK, CMake, Shizuku versions
├── CONTRIBUTING.md             # Contributor guidelines & safety invariants
├── SECURITY.md                 # Vulnerability disclosure & trust model summary
├── CHANGELOG.md                # Release history
└── LICENSE                     # MIT License
```

---

## Getting Started (Build & Run)

### Prerequisites
- **Node.js:** `22.12+` (React Native `0.88.1`)
- **JDK:** JDK `17`–`21` (built locally with JDK `19.0.1`)
- **Android SDK:** `compileSdk 37`, `targetSdk 36`, `minSdk 24`, Build-Tools `37.0.0`, NDK `27.1.12297006`, CMake `3.22.1`
- **Target Device / Companion App:** Physical Android device (e.g., Pixel 6) with **Shizuku** (`>= v11`) installed

### 1. Install Dependencies & Verify Frontend
```bash
npm install
npm run typecheck
npx jest --ci --verbose
```

### 2. Run Android Kotlin Tests
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-19"
$env:ANDROID_HOME = "C:\Android\sdk"
cd android
.\gradlew.bat testDebugUnitTest compileDebugAndroidTestKotlin --no-daemon --console=plain
```

### 3. Build Standalone Offline Debug APK (Bundles JS Inside APK)
`android/app/build.gradle` sets `debuggableVariants = ["debugOptimized"]` so `assembleDebug` embeds `assets/index.android.bundle` directly inside the APK (no Metro dev server required):

```powershell
# Recommended helper on low-RAM Windows machines (runs single-threaded CMake + arm64-v8a)
.\fast_build.ps1 -Mode debug
```

Install onto your Android device:
```powershell
adb install -r "Stape Print.apk"
```

### 4. Production Release Signing Setup
Never commit real signing keystores or passwords. Supply your release keystore through environment variables before running `assembleRelease`:
```powershell
$env:STATEPRINT_KEYSTORE_PATH = "C:\secure\stateprint-release.jks"
$env:STATEPRINT_KEYSTORE_PASSWORD = "<store-password>"
$env:STATEPRINT_KEY_ALIAS = "<key-alias>"
$env:STATEPRINT_KEY_PASSWORD = "<key-password>"
.\fast_build.ps1 -Mode release
```

---

## Verified Automated Checks

| Suite | Scope | Verified Result |
| :--- | :--- | :--- |
| TypeScript (`tsc --noEmit`) | All strict TS source, TurboModule spec, and tests | **Exit `0`** |
| Jest + RN Testing Library | 4 suites (`App`, `bridgeError`, `screens`, `compareAndRestore`) | **`4/4` suites, `9/9` tests passed** |
| Kotlin JUnit (`testDebugUnitTest`) | 6 suites (`DomainArchitecture`, `PrivilegedAndInspection`, `SecurityAndSnapshot`, `DiffEngine`, `RestoreEngine`, `ExportImport`) | **`6/6` suites, `27/27` tests passed** |
| Instrumentation Compile (`compileDebugAndroidTestKotlin`) | `StateprintDatabaseTest` (Room + Keystore end-to-end test) | **Compiled cleanly** |

> For physical device testing steps, known host/OS limitations, and Play `QUERY_ALL_PACKAGES` disclosure notes, see [`docs/LIMITATIONS.md`](docs/LIMITATIONS.md) and [`docs/TESTING.md`](docs/TESTING.md).
