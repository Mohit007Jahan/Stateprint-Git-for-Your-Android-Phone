# Stateprint — System Architecture

## 1. Layered Architecture Overview

Stateprint enforces strict process and module boundaries so that React Native UI code never touches privileged Android APIs directly, and the privileged Shizuku `UserService` never holds persistent storage, encryption keys, or UI logic.

```text
+-------------------------------------------------------------------+
|                   NORMAL APP PROCESS (dev.stateprint.android)     |
|                                                                   |
|  +-------------------------------------------------------------+  |
|  | React Native UI (TypeScript strict, Navigation, Zustand,    |  |
|  | TanStack Query) — src/features/*, src/components/*          |  |
|  +------------------------------+------------------------------+  |
|                                 | Typed Native Calls & Events     |
|  +------------------------------v------------------------------+  |
|  | TurboModule Bridge (specs/NativeStateprint.ts +             |  |
|  | NativeStateprintModule.kt + StateprintEventEmitter.kt)      |  |
|  +------------------------------+------------------------------+  |
|                                 |                                 |
|  +------------------------------v------------------------------+  |
|  | Kotlin Application Engine (StateprintFacade, Domain UseCases|  |
|  | SnapshotEngine, DiffEngine, RestoreEngine, Export/Import)   |  |
|  +--------------+-------------------------------+--------------+  |
|                 |                               |                 |
|  +--------------v--------------+ +--------------v--------------+  |
|  | Local Security & Storage    | | Shizuku Lifecycle Manager   |  |
|  | - KeystoreManager (AES-GCM) | | - ShizukuManager            |  |
|  | - Room (StateprintDatabase) | | - ShizukuPermissionManager  |  |
|  | - SnapshotCipher            | | - UserServiceConnector      |  |
|  +-----------------------------+ +--------------+--------------+  |
+-------------------------------------------------|-----------------+
                                                  | Binder IPC (AIDL)
+-------------------------------------------------v-----------------+
|             PRIVILEGED USER SERVICE PROCESS (:privileged)         |
|             Identity: UID 2000 (Shell) or UID 0 (Root)            |
|                                                                   |
|  - StateprintUserService (IStateprintUserService.Stub)            |
|  - CapabilityDetector (UID, API, operation probes)                |
|  - SystemSettingsBackend (Strict allowlist only)                  |
|  - PackageInspectionBackend (Paginated current-user metadata)     |
|  - AppOpsBackend (Read-only inspection)                           |
|  - SafeOperationRegistry + SafeCommandExecutor (ProcessBuilder)   |
+-------------------------------------------------------------------+
```

---

## 2. Responsibility Boundaries

### TypeScript Frontend (`src/`, `specs/`)
- Owns screens, navigation, design system, form validation, UI state (Zustand), query caching (TanStack Query), human-readable error mapping, and typed bridge invocation.
- **Forbidden:** Direct AIDL calls, raw SQL/database access, encryption key handling, or constructing shell commands.

### Frontend Diagnostics (`src/services/diagnosticsRecorder.ts`) & Native Crash Buffer (`NativeDiagnosticsLog.kt`)
- Captures JS unhandled exceptions (`ErrorUtils`), React `ErrorBoundary` render faults, TurboModule bridge rejections, and uncaught native thread exceptions (`stateprint_diagnostics.jsonl`).
- Redacts passwords and tokens automatically before local persistence or user-initiated `Share / Copy Full Problem Report`.

### Native Bridge (`android/app/src/main/java/dev/stateprint/android/bridge/`)
- Exposes `NativeStateprint` via React Native Codegen (`NativeStateprintSpec`).
- Translates Kotlin domain results and typed `StateprintError` codes to JS promises and throttled `DeviceEventEmitter` / TurboModule events.

### Kotlin Domain & Engines (`domain/`, `snapshot/`, `diff/`, `restore/`, `export/`, `security/`, `database/`, `data/`)
- Pure domain models and use cases decoupled from React Native and Android View classes.
- Snapshot collection, normalization, canonical serialization, SHA-256 hashing, AES-256-GCM encryption via Android Keystore, Room persistence, deterministic typed diffing, safe restore orchestration, and encrypted archive export/import.

### Shizuku Manager (`shizuku/`)
- Manages `ShizukuProvider` integration, Sui auto-initialization, Binder received/dead listeners, permission request/result lifecycle, server version checking, and `UserService` binding/unbinding/reconnection.
- Implements the 14-state connection state machine.

### Privileged UserService (`privileged/`)
- Runs in a separate Shizuku-managed process under UID 2000 (shell) or UID 0 (root).
- Implements a narrow, explicit AIDL contract (`IStateprintUserService.aidl`) with parameter validation, bounded pagination, timeouts, and `destroy()` (`System.exit(0)`).
- **Forbidden:** Room database access, Android Keystore access, React Native references, or generic shell command execution.

---

## 3. Dependency Flow Rules

1. `UI -> Feature Services -> NativeStateprint TurboModule -> StateprintFacade`.
2. `Domain` depends on nothing in `bridge/`, `shizuku/` framework details, or React Native.
3. `Data / Snapshot / Diff / Restore / Export` implement domain repository/engine contracts.
4. `Privileged` depends only on Android framework/privileged APIs and shared pure Kotlin DTO/validation contracts — never on `database/` or `security/`.
