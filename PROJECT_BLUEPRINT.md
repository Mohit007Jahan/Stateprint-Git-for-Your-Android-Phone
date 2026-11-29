# Stateprint — Project Blueprint

**Tagline:** Git for Your Android Phone  
**Application ID:** `dev.stateprint.android`  
**Platform:** Android (React Native + Kotlin + Shizuku)  
**Architecture Style:** Local-first, offline-first, modular, allowlist-driven

---

## 1. Product Vision and Central Principle

Stateprint gives Android users a verifiable, local version history of their supported device configuration. Users can inspect supported settings, installed applications, and read-only AppOps state; capture encrypted snapshots; compare snapshots with a typed deterministic diff engine; safely restore allowlisted settings with pre-restore safety checkpoints, optimistic concurrency checks, read-back verification, and compensation rollback; and transfer snapshots manually via password-encrypted archives.

> **Central Principle:** Never claim that a device state was captured, changed, restored, or verified unless the corresponding operation actually happened and its result was checked.

---

## 2. Non-Negotiable Scope & Restrictions

### Explicitly Excluded (Never Include)
- Cloud backends, Firebase, Supabase, user accounts, cloud sync, remote analytics, or advertising SDKs.
- Mandatory root access or treating Shizuku (UID 2000 shell) as equivalent to root (UID 0).
- Arbitrary shell command execution (e.g., no `executeShellCommand(String)` bridge or string concatenation).
- Reading/backing up private app data directories, passwords, auth tokens, messages, contacts, call logs, IMEI, SIM IDs, hardware serials, or precise location history.
- App uninstalling, clearing app data, or disabling essential/user packages during MVP restore.
- Modifying AppOps during MVP restore.

### Offline-First Guarantee
All core workflows (inspection, snapshotting, comparison, restore, history, encrypted export/import) operate completely offline.

---

## 3. MVP Feature Scope

1. **Shizuku Connection & Privilege Inspector**
   - Official `dev.rikka.shizuku:api` & `provider` (`13.1.5`), Sui compatibility, Binder lifecycle listeners, explicit 14-state connection machine, UID inspection (UID 2000 vs UID 0 vs normal app), and isolated `UserService` over typed AIDL.
2. **Per-Operation Capability Detection Engine**
   - Evaluates every capability individually by API level, execution identity, required permission, Binder/backend support, and live runtime probes. Never infers broad access from Shizuku connection alone.
3. **Configuration Inspection (Strict Allowlist)**
   - **System Settings (Initial MVP Allowlist):**
     - `window_animation_scale` (`global` / `window_animation_scale`)
     - `transition_animation_scale` (`global` / `transition_animation_scale`)
     - `animator_duration_scale` (`global` / `animator_duration_scale`)
     - `screen_timeout` (`system` / `screen_off_timeout`)
     - `font_scale` (`system` / `font_scale`)
     - Optional post-verification candidates: `screen_brightness_mode`, `screen_brightness`.
   - **Installed Package Inventory:** Paginated metadata (package name, label, versionName, versionCode, system/user flag, enabled state, inspection status) for the current Android user/profile, plus conservative protected-package policy.
   - **AppOps Inspector (Read-Only):** Per-selected-package readable AppOps operations with normalized mode mapping (`ALLOWED`, `IGNORED`, `DENIED`, `DEFAULT`, `FOREGROUND`, `UNKNOWN`, `UNAVAILABLE`).
4. **Snapshot Engine & Git-Like Lineage**
   - Typed records with explicit capture status (`CAPTURED`, `UNAVAILABLE`, `UNSUPPORTED`, `FAILED`, `NOT_SELECTED`).
   - Deterministic canonical serialization + SHA-256 integrity hashing.
   - Parent-child lineage, named snapshots, descriptions, tags, and explicit incomplete-capture tracking.
5. **Encrypted Local Storage (Room + Android Keystore)**
   - AES-256-GCM payload encryption with unique random 12-byte IVs via Android Keystore (`StateprintDatabase` in normal app process only).
   - Non-destructive versioned Room migrations and `android:allowBackup="false"` / explicit backup exclusion rules.
6. **Deterministic Typed Diff Engine**
   - Record-level comparison (`ADDED`, `REMOVED`, `MODIFIED`, `UNCHANGED`, `UNSUPPORTED`, `UNKNOWN`, `NOT_CAPTURED`) with restorability metadata and warnings.
7. **Safe Restore Engine**
   - Allowlisted settings only, explicit restore plan & preview, optimistic concurrency checks, mandatory verified pre-restore safety snapshot, sequential execution with read-back verification, safe compensation rollback, idempotent operation IDs, full audit trail, and interrupted-session recovery.
8. **Encrypted Manual Export & Import**
   - Versioned archive (`manifest.json`, `encrypted-payload.bin`, `integrity.json`) using PBKDF2-HMAC-SHA256 / Argon2id (never persisting the password), strict schema/size/path-traversal validation, and zero automatic device modification on import.

---

## 4. Major Architectural Decisions

| Decision | Choice | Rationale |
| :--- | :--- | :--- |
| Frontend Language | Strict TypeScript (React Native) | Strong typing, zero `any`, clean separation from native logic |
| Native Bridge | Turbo Native Module (`NativeStateprint`) with Codegen | Required by React Native 0.88 New Architecture |
| State Management | Zustand (UI state) + TanStack Query (async native queries) | Lightweight, predictable cache invalidation |
| Navigation | React Navigation (5 bottom tabs + modal/detail stacks) | Native-feeling navigation for Home, History, Compare, Device, Settings |
| Privileged Layer | Isolated Shizuku `UserService` + narrow typed AIDL | Runs as UID 2000/0 without exposing Room/Keystore or raw shell |
| Persistence | Room + SQLite in normal app process | Keystore & Room cannot safely live in shell/root UserService |
| Encryption | Android Keystore AES-256-GCM (local) + PBKDF2/AES-256-GCM (export) | Hardware-backed local key protection + portable encrypted archives |

---

## 5. Future Roadmap (Post-MVP)

- **v1.1:** Richer lineage visualization, advanced snapshot filtering, detailed diff explanations.
- **v1.2:** Additional verified settings, OEM capability adapters, conditional re-enable of disabled third-party packages.
- **v1.3:** Named experiment profiles and baseline-vs-experiment reproducibility reports.
- **v2.0:** Named branches, selective merging, cross-device configuration transfer adapters.
