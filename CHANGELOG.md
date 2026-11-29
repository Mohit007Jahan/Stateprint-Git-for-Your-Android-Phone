# Changelog

All notable changes to **Stateprint** (`dev.stateprint.android`) are documented in this file.

## [1.1.0] - 2026-11-29

### Added
- **Live Device Diff (`git status`):** Compare any saved snapshot directly against the live phone (`compareSnapshotWithLive`), cherry-pick modified allowlisted settings back to baseline (`Revert X to A`), and share formatted Markdown diff changelogs (`exportMarkdownDiff`).
- **Silent Shizuku Auto-Connect & OS Drift Alerts:** Automatically binds `StateprintUserService` on launch/resume when permission is already granted (`ShizukuManager.autoConnectIfGranted`), plus a Dashboard banner when OS release/SDK changes relative to the latest snapshot.
- **Extended Read-Only Inspection & Dangerous Permission Drift:** Inspects `peak_refresh_rate`, `min_refresh_rate`, `night_display_activated`, `private_dns_mode`, `show_touches`, Default Launcher/Browser/IME/Accessibility handlers (`getExtendedTelemetry`), and per-package granted dangerous permissions (`grantedDangerousPermissions`) tracked in diffs.
- **Curated Safe Config Presets & Safety Snapshot Pruning:** Added `RestorePresetPolicy` + `RestorePlanner.buildPresetPlan` (`snappy_ui`, `balanced_default`, `comfortable_reading`) executed via `RestoreExecutor`, and `pruneSafetySnapshots` (preserving newest 3 safety checkpoints and all user snapshots).
- **Visual Git Commit Tree & Biometric App Lock:** Added a vertical commit rail in `HistoryScreen` with `Compare Live` actions and optional `androidx.biometric:biometric:1.1.0` screen lock gate (`authenticateBiometric`).
- **Complete 9-Chapter User Guide:** Searchable, expandable end-to-end guide ([UserGuideScreen.tsx](src/features/guide/UserGuideScreen.tsx)) covering setup through restore, exports, and troubleshooting.

## [1.0.0] - 2026-11-29

### Added
- **React Native 0.88.1 New Architecture Foundation:** Strict TypeScript TurboModule bridge (`specs/NativeStateprint.ts`), Codegen integration, Bridgeless-compatible `DeviceEventEmitter` event subscriptions, dark/light theme system backed by `SharedPreferences`, React Query caching, and custom vector-style navigation glyphs with gesture-bar safe-area insets.
- **Shizuku Privileged Integration (`dev.rikka.shizuku` 13.1.5):** `ShizukuProvider` manifest setup with Sui compatibility, 14-state `ShizukuManager` lifecycle machine, isolated `:privileged` `StateprintUserService` over narrow AIDL (`IStateprintUserService.aidl`), UID classification (`ROOT`, `SHELL`, `NORMAL_APP`), and `SafeOperationRegistry` + `SafeCommandExecutor` (`ProcessBuilder` arrays only).
- **Per-Operation Capability & Configuration Inspection:** `CapabilityDetector` per-operation live probes, allowlisted `SystemSettingsBackend` with typed canonical normalization, paginated cached `PackageInspectionBackend` with `ProtectedPackagePolicy`, and read-only `AppOpsBackend`.
- **Encrypted Room Storage & Security Layer:** 8-entity versioned `StateprintDatabase` (`Room 2.7.2` + KSP), Android Keystore `AES/GCM/NoPadding` (`SnapshotCipher` letting Keystore generate hardware-backed 96-bit IVs), canonical JSON SHA-256 hashing (`SnapshotHasher`), `SensitiveDataFilter`, and `allowBackup="false"` backup exclusion XMLs.
- **Snapshots, Deterministic Diff Engine & Safe Restore Engine:** Parent-child snapshot lineage, incomplete-capture classification, deterministic typed `DiffEngine` + `DiffClassifier`, `RestorePlanner` with one-time confirmation tokens, mandatory pre-restore safety snapshots, optimistic concurrency checks, sequential `RestoreExecutor`, read-back `RestoreVerifier`, reverse `CompensationManager`, and interrupted-session recovery tracking.
- **Encrypted Portable Archives:** `ExportManager` / `ImportManager` / `ExportCipher` (`PBKDF2WithHmacSHA256` + `AES-256-GCM`) + `ArchiveValidator` (entry limits, uncompressed bounds, path traversal defense, integrity hashing) integrated with Android SAF file pickers.
- **In-App Problem Log & Diagnostics System:** `NativeDiagnosticsLog` persistent JSONL crash/error ring buffer with uncaught exception handler + frontend `diagnosticsRecorder` (global JS errors, `ErrorBoundary` React crashes, bridge rejections) with 1-tap `Share / Copy Full Problem Report` and inline selectable preview.
- **Brand Identity & Build Packaging:** Adaptive vector launcher icon + monochrome layer + multi-DPI PNG mipmaps, matching `BrandLogo` splash/hero mark, ProGuard/R8 release rules, env-var release signing config, and bundled offline APK output (`debuggableVariants = ["debugOptimized"]`).
