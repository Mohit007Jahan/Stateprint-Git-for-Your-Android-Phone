# Stateprint — Security & Privacy Architecture

## 1. Threat Model & Trust Boundaries

| Boundary | Threat | Mitigation |
| :--- | :--- | :--- |
| React Native JS <-> Native Bridge | Malicious/buggy JS invoking arbitrary privileged commands | No generic shell execution API exists. `NativeStateprint` exposes only typed domain methods; every setting/operation ID is validated against an allowlist in Kotlin **and** re-validated in the `UserService`. |
| App Process <-> Shizuku UserService | Confused deputy / injection over Binder IPC | Narrow explicit AIDL interface; `SafeOperationRegistry` allowlist; `ProcessBuilder` argument arrays only (no `sh -c`); strict parameter range & regex validation. |
| Local Snapshot Storage | Unauthorized offline extraction or cloud backup leakage | Snapshot payloads are encrypted with AES-256-GCM using Android Keystore keys before Room persistence. `android:allowBackup="false"` and explicit `data_extraction_rules` / `backup_rules` exclude Room DBs and key prefs. |
| Exported Snapshot Archives | Password brute force, tampering, path traversal, zip bombs | PBKDF2-HMAC-SHA256 (high iteration count, random salt) + AES-256-GCM authenticated encryption + SHA-256 integrity manifest + strict entry-count, uncompressed-size, and canonical-path checks before extraction. |
| System Modification (Restore) | Bricking/breaking device settings, silent partial writes, stale overwrite | Strict MVP allowlist (5 settings), optimistic concurrency check right before write, mandatory verified pre-restore safety snapshot, read-back verification, safe compensation rollback, and explicit recovery reports. |

---

## 2. Key Management & Local Encryption

- **Keystore Alias:** `dev.stateprint.snapshot.master.v1` stored in Android Keystore (`KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT`).
- **Cipher:** `AES/GCM/NoPadding`, 256-bit key, 96-bit (12-byte) `SecureRandom` IV generated freshly for **every** encryption operation, 128-bit GCM authentication tag.
- **Failure Handling:** If the Android Keystore key is invalidated or unavailable, `KeystoreManager` surfaces `ENCRYPTION_ERROR` and preserves existing encrypted database rows untouched (never silently deletes snapshots).
- **Separation of Concerns:** Room metadata (IDs, names, timestamps, hashes, schema versions) stays queryable in SQLite while snapshot payloads (`SnapshotPayloadEntity`) are stored encrypted.

---

## 3. Data Collection Policy & Exclusions

### Collected (Strictly Allowlisted)
- Non-identifying device profile: manufacturer, model, product, Android release, SDK level, and a non-sensitive compatibility signature.
- Allowlisted system settings (animation scales, screen timeout, font scale; optional verified brightness settings).
- Current-user installed package metadata (package name, label, version, system/user flag, enabled state).
- Read-only AppOps modes for user-selected packages.

### Explicitly Never Collected
- Passwords, credentials, or authentication tokens.
- Private app data directories (`/data/data/...`) or app databases.
- Messages, contacts, call logs, accounts, or precise location history.
- Hardware serial numbers, IMEI, IMSI/SIM identifiers, MAC addresses, or Advertising IDs.

`SensitiveDataFilter` enforces field allowlisting and rejects forbidden keys before serialization or persistence.

---

## 4. Permissions & Manifest Hygiene

- **Normal Operation:** Zero network permissions required for snapshot/compare/restore/export/import.
- **Shizuku Provider:** `rikka.shizuku.ShizukuProvider` exported with `android:permission="android.permission.INTERACT_ACROSS_USERS_FULL"` per official Shizuku docs.
- **Package Visibility:** `QUERY_ALL_PACKAGES` is declared **only** for Stateprint's core user-facing installed application inventory & AppOps inspector, documented transparently in the Privacy screen and `LIMITATIONS.md` for Google Play policy review; fallback behavior marks partial inventory clearly if restricted.
- **Backup Exclusion:** `android:allowBackup="false"` plus `fullBackupContent` and `dataExtractionRules` excluding `databases/` and `shared_prefs/`.
