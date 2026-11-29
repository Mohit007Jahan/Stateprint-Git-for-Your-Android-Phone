# Security Policy

Stateprint is built as an **offline-first, local-first privileged Android utility** with strict trust boundaries. We take security vulnerabilities, privilege escalation risks, and data-exposure bugs seriously.

## Trust Model Summary

- **No Arbitrary Shell Execution:** Neither React Native nor Kotlin exposes raw `sh -c` execution. All privileged operations run over a narrow explicit AIDL contract ([IStateprintUserService.aidl](android/app/src/main/aidl/dev/stateprint/android/privileged/IStateprintUserService.aidl)) backed by allowlisted `ProcessBuilder` argument arrays ([SafeOperationRegistry.kt](android/app/src/main/java/dev/stateprint/android/privileged/SafeOperationRegistry.kt)).
- **Explicit Privilege Separation:** The `:privileged` Shizuku `UserService` process holds **zero** Room database code, Keystore keys, UI references, or network stack.
- **Encrypted Local Persistence:** Snapshot payloads are encrypted with Android Keystore `AES/GCM/NoPadding` (256-bit key, hardware-generated random 96-bit IV per write) and verified with canonical SHA-256 hashes before persistence in Room (`android:allowBackup="false"`).
- **Encrypted Portable Exports:** `.spexport` archives use user-provided passwords via `PBKDF2WithHmacSHA256` + `AES-256-GCM` with `integrity.json` verification and bounded archive validation (size, entry count, path-traversal prevention). Passwords are never persisted.
- **No Cloud / Telemetry / Ads:** Stateprint contains zero analytics, ad SDKs, crash-reporting uploads, or production network calls.

## Reporting a Vulnerability

If you discover a security issue (e.g., Keystore mishandling, archive validation bypass, AIDL privilege bypass, sensitive data leakage in diagnostics logs, or restore allowlist bypass):

1. **Do not** open a public issue with exploit details before triage.
2. Open a **GitHub Security Advisory** (Private Vulnerability Reporting) in the repository's **Security** tab, or contact the maintainer directly.
3. Include affected version, Android OS/device, reproduction steps, and sanitized log output if applicable.
