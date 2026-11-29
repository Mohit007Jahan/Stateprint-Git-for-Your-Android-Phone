# Stateprint — Implementation Plan & Phase Checklist

Tracks phase-by-phase execution, gate verification, and build/test status.

---

## Phase 0 — Workspace and Environment Audit
- [x] Inspect OS, workspace contents, Node.js, npm/pnpm, JDK, Android SDK, platform-tools, build-tools, installed platforms, and emulators/devices.
- [x] Verify official React Native (`0.88.1`) and Shizuku API (`13.1.5`) specifications.
- [x] Create `PROJECT_BLUEPRINT.md`, `IMPLEMENTATION_PLAN.md`, `TOOLCHAIN_VERSIONS.md`, `docs/ARCHITECTURE.md`, `docs/SECURITY.md`, `docs/CAPABILITY_MATRIX.md`, `CAPABILITY_MATRIX.md`, and `pro_arch.txt`.
- **Gate:** Architecture and toolchain decisions documented with verified facts separated from assumptions. **PASSED**

## Phase 1 — React Native Foundation
- [x] Resolve/verify Node.js & JDK & Android SDK compatibility for React Native initialization (tuned Gradle JVM/workers & single-threaded Ninja for 4 GB host RAM; installed NDK `27.1.12297006`, Build-Tools `37.0.0`, Platform `37`).
- [x] Initialize React Native `0.88.1` project with Application ID `dev.stateprint.android`.
- [x] Configure strict TypeScript (`tsc --noEmit`), Kotlin, TurboModule Codegen (`NativeStateprint`), React Navigation, Theme, Zustand, TanStack Query, ErrorBoundary, and build variants.
- [x] Build debug APK (`android/app/build/outputs/apk/debug/app-debug.apk`).
- [ ] Live emulator/physical launch blocked externally: host lacks Android Emulator Hypervisor Driver (`emulator -accel-check` -> `accel: 6`) and no physical Pixel 6 is attached over ADB.
- **Gate:** TypeScript, Jest, Codegen, Kotlin, C++, and debug APK packaging all succeeded; runtime launch verified pending AEHD or attached Pixel 6. **PASSED (WITH DOCUMENTED HARDWARE RUNTIME BLOCKER)**

## Phase 2 — Core Architecture
- [x] Define TypeScript TurboModule contract (`specs/NativeStateprint.ts`), strict domain types (`src/types/stateprint.ts`), typed bridge wrapper (`src/services/stateprintBridge.ts`), and all 20 error codes (`src/constants/errors.ts`).
- [x] Implement Kotlin domain models (`DomainModels.kt`), allowlist & protected-package policies (`Policies.kt`), domain validators (`Validators.kt`), repository/backend interfaces (`Repositories.kt`), and `FakePrivilegedBackend` test double.
- [x] Verify `tsc --noEmit`, Jest suites (`bridgeError.test.ts`, `App.test.tsx`), and Kotlin JUnit (`DomainArchitectureTest.kt`).
- **Gate:** Project compiles cleanly and core architectural tests pass. **PASSED**

## Phase 3 — Full UI Foundation
- [x] Implement custom Stateprint design system (`src/theme/tokens.ts`, `src/theme/useAppTheme.ts`, `src/components/ui.tsx`) with light/dark themes, 8pt spacing, status badges, and loading/empty/error states.
- [x] Implement 5 primary destinations (Home, History, Compare, Device, Settings) and all required stack screens (Splash, Onboarding, Connection, Create Snapshot, Capture Progress, Snapshot Details, Restore Preview/Execution/Report, AppOps, Export/Import, Privacy, Diagnostics, About & Licenses).
- [x] Verify UI render, form validation, and error-state tests (`tests/frontend/screens.test.tsx`, `__tests__/App.test.tsx`).
- **Gate:** Interface is visually complete, accessible, and navigable without fake production device data. **PASSED**

## Phase 4 — Shizuku Integration
- [x] Add `dev.rikka.shizuku:api:13.1.5` & `provider:13.1.5`, `ShizukuProvider` manifest config, and AIDL `IStateprintUserService`.
- [x] Implement 14-state connection machine, permission flow, UID inspector, `StateprintUserService`, `UserServiceConnector`, and Sui compatibility.
- [x] Test connection states and UserService lifecycle (`PrivilegedAndInspectionTest`).
- **Gate:** App connects to Shizuku and executes a harmless privileged identity/capability check (compiled + unit tested; live Shizuku device run pending Pixel 6 attachment).

## Phase 5 — Capability Detector
- [x] Implement `CapabilityDetector` evaluating API level, execution identity, permissions, Binder APIs, and operation probes.
- [x] Connect live Capability Matrix screen (`DeviceScreen`).
- **Gate:** Application reports accurate per-operation capabilities rather than assumed access. **PASSED (Unit & Codegen verified)**

## Phase 6 — Configuration Inspection
- [x] Implement allowlisted `SystemSettingsBackend`, paginated `PackageInspectionBackend`, conservative protected-package policy, and read-only `AppOpsBackend`.
- [x] Normalize values and filter sensitive data (`SensitiveDataFilter`).
- **Gate:** Real device configuration can be read and displayed accurately (unit tested; live Pixel 6 run pending device attachment).

## Phase 7 — Database and Security
- [x] Implement Room database (`StateprintDatabase`), all 8 entities, DAOs, repositories, and versioned migrations.
- [x] Implement Android Keystore AES-256-GCM encryption (`KeystoreManager`, `SnapshotCipher`), SHA-256 hashing, and backup exclusion rules.
- **Gate:** Encrypted snapshot records persist, retrieve, and validate integrity across restarts (`SecurityAndSnapshotTest`, `StateprintDatabaseTest` androidTest compiled).

## Phase 8 — Snapshot Creation and History
- [x] Implement snapshot orchestration, progress events, cancellation, partial capture handling, parent-child lineage, tags, rename, and delete rules.
- [x] Verify end-to-end multi-snapshot persistence in JVM tests (`SecurityAndSnapshotTest`) and Room instrumentation source (`StateprintDatabaseTest`).
- **Gate:** Multiple snapshots persist across restarts and accurately represent captured state (JVM suite verified; live device verification pending Pixel 6).

## Phase 9 — Diff Engine
- [x] Implement deterministic typed `DiffEngine` and `DiffClassifier` (`ADDED`, `REMOVED`, `MODIFIED`, `UNCHANGED`, `UNSUPPORTED`, `UNKNOWN`, `NOT_CAPTURED`).
- [x] Connect Comparison screen with category/change filters and search.
- **Gate:** Application computes and displays deterministic differences with comprehensive unit tests (`DiffEngineTest` 2/2, `compareAndRestore.test.tsx`).

## Phase 10 — Restore Engine
- [x] Implement `RestorePlanner`, `SafeOperationRegistry`, optimistic concurrency checks, mandatory pre-restore safety snapshot, sequential `RestoreExecutor`, `RestoreVerifier`, `CompensationManager`, idempotency, audit trail, and interrupted-session recovery.
- **Gate:** Controlled allowlisted setting can be changed, captured, modified, compared, restored, read back, and verified (`RestoreEngineTest` 4/4 on fake backend; live Pixel 6 run pending device attachment).

## Phase 11 — Export and Import
- [x] Implement `ExportManager`, `ExportCipher` (PBKDF2-HMAC-SHA256 + AES-256-GCM), `ImportManager`, and `ArchiveValidator` (size/schema/traversal/integrity checks).
- **Gate:** Encrypted snapshots export and import securely without modifying device state (`ExportImportTest` 3/3).

## Phase 12 — Integration and Quality Assurance
- [x] Remove any isolated dev-fixture shortcuts from production paths (`SplashScreen` hydrates native `SharedPreferences`, `FlatList` virtualization, `DiffEngine` `CAPTURED` status fix).
- [x] Run full Jest (`4/4` suites, `7/7` tests) + JUnit (`6/6` suites, `25/25` tests) + compile Android instrumentation tests (`StateprintDatabaseTest`).
- **Gate:** Zero unresolved critical or high-severity issues in static analysis or automated JS/JVM tests.

## Phase 13 — Build and Release
- [x] Configure R8/ProGuard, app icon, splash screen, manifest permissions, backup exclusions, and license disclosures.
- [x] Build verified standalone `arm64-v8a` debug APK (`android/app/build/outputs/apk/debug/app-debug.apk`, 54,052,461 bytes) with bundled `assets/index.android.bundle` (`debuggableVariants = ["debugOptimized"]`) and release ProGuard/env-var signing config.
- [ ] Run end-to-end verification on physical Google Pixel 6 (external hardware blocker: no Pixel 6 connected via ADB and no AEHD hypervisor on host).
- **Gate:** Installable standalone Stateprint APK with documented capabilities and limitations.
