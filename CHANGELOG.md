# Changelog

All notable changes to **Stateprint** (`dev.stateprint.android`) are documented in this file.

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
