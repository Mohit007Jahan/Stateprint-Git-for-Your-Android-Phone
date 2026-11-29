# Stateprint — Testing Strategy & Procedures

## 1. TypeScript / React Native Tests (Jest + React Native Testing Library)
Run from repository root:
```powershell
npm run typecheck
npx jest --ci --verbose
```
Covered suites (`4/4` suites, `9/9` tests):
- `tests/frontend/bridgeError.test.ts`: All 20 `StateprintErrorCode` mappings, fallback normalization, password redaction, and JS/native problem report merging/formatting (`diagnosticsRecorder`).
- `__tests__/App.test.tsx`: Splash (`SharedPreferences` UI preference hydration) -> Onboarding -> Dashboard navigation with device metadata.
- `tests/frontend/screens.test.tsx`: Create Snapshot form validation, native failure `ErrorStateView` rendering, and Complete Step-by-Step User Guide chapter search.
- `tests/frontend/compareAndRestore.test.tsx`: Snapshot diff presentation/expansion and Restore Preview stable `settingId` selection & empty-selection guard.

## 2. Kotlin JVM Unit Tests (JUnit 4 + Coroutines Test)
Run from `android/` (`JAVA_HOME` set, tuned for 4 GB host):
```powershell
.\gradlew.bat testDebugUnitTest --no-daemon --console=plain
```
Covered suites (`6/6` suites, `27/27` tests):
- `DomainArchitectureTest` (6 tests): Allowlist bounds/canonical normalization, `ProtectedPackagePolicy`, `DomainValidators`, `FakePrivilegedBackend` apply/verify & concurrent modification detection.
- `PrivilegedAndInspectionTest` (6 tests): `SafeOperationRegistry` arg arrays, non-allowlisted key rejection, optional-disabled write rejection, `AppOpsBackend` parsing & normalization, `PrivilegeInspector` UID mapping.
- `SecurityAndSnapshotTest` (4 tests): `SnapshotCipher` AES-256-GCM encryption/decryption unique IVs, tamper detection, missing-key `ENCRYPTION_ERROR`, `SensitiveDataFilter` redaction, `SnapshotManager` parent-child lineage & disconnect incomplete capture.
- `DiffEngineTest` (3 tests): Identical snapshots zero-diff, modified settings, added packages, read-only AppOps classification, Markdown changelog export, and dangerous permission grant drift detection.
- `RestoreEngineTest` (5 tests): Pre-restore safety snapshot, confirmation token validation, optimistic concurrency abort, verification-failure reverse compensation rollback, and curated `snappy_ui` preset restore verification.
- `ExportImportTest` (3 tests): Password-encrypted export/import roundtrip without device mutation, wrong password rejection, tampered payload rejection, path-traversal rejection.

## 3. Physical Pixel 6 & Shizuku Verification Procedure
Because the build host lacks hardware virtualization for the emulator (`emulator -accel-check` -> `accel: 6`), end-to-end device verification runs on a physical Android device (e.g., Google Pixel 6):
1. Install `Stape Print.apk` (built from `android/app/build/outputs/apk/debug/app-debug.apk` with `debuggableVariants = ["debugOptimized"]` bundling `index.android.bundle` offline) via `adb install -r "Stape Print.apk"`.
2. Start Shizuku separately (Wireless Debugging or root/Sui).
3. Open **Stateprint -> Shizuku Connection** (subsequent opens auto-connect silently when permission is granted) and verify UID `2000` (`SHELL`) or `0` (`ROOT`) and live **Device -> Capabilities / Settings / Apps**.
4. Capture *"Clean Baseline"* -> change *Window animation scale* in Android Developer Options -> test **Live Phone (git status)** diff, **Compare** -> **Restore Preview -> Execute**, **Curated Config Presets**, **Markdown Diff Share**, **Export & Re-Import** `.spexport` archive, and **Diagnostics & Problem Log**.
