# Stateprint — Shizuku Integration Specification

## 1. Dependencies & Manifest Setup
- Dependencies: `dev.rikka.shizuku:api:13.1.5` and `dev.rikka.shizuku:provider:13.1.5` in `android/app/build.gradle`.
- Provider: `rikka.shizuku.ShizukuProvider` registered in `AndroidManifest.xml` with `android:authorities="${applicationId}.shizuku"`, `android:exported="true"`, `android:multiprocess="false"`, and `android:permission="android.permission.INTERACT_ACROSS_USERS_FULL"`.
- Package visibility: `<queries><package android:name="moe.shizuku.privileged.api" /></queries>` allows checking whether Shizuku is installed on Android 11+.
- Sui compatibility: Handled automatically by `ShizukuProvider` (Shizuku API >= 12.1.0); detected via `Sui.isSui()`.

## 2. 14-State Connection Machine (`ShizukuManager.kt`)
Explicit states:
`NOT_CHECKED`, `SHIZUKU_NOT_INSTALLED`, `SHIZUKU_STOPPED`, `BINDER_UNAVAILABLE`, `PERMISSION_REQUIRED`, `PERMISSION_REQUESTING`, `PERMISSION_DENIED`, `CONNECTED_SHELL`, `CONNECTED_ROOT`, `SERVICE_STARTING`, `SERVICE_READY`, `SERVICE_DISCONNECTED`, `UNSUPPORTED_VERSION`, `ERROR`.

## 3. Privilege Distinction
- `PrivilegeInspector.classifyUid(uid)`:
  - `0` → `ExecutionIdentity.ROOT`
  - `2000` → `ExecutionIdentity.SHELL`
  - Any app UID → `ExecutionIdentity.NORMAL_APP`
- `CapabilityDetector` probes every capability individually instead of assuming Shizuku grants blanket write access.

## 4. AIDL & UserService (`IStateprintUserService.aidl`, `StateprintUserService.kt`)
- Runs in isolated `:privileged` process via `Shizuku.UserServiceArgs(...).daemon(false).processNameSuffix("privileged")`.
- Exposes only narrow typed methods (`getRuntimeInfo`, `getCapabilities`, `inspectSystemSettings`, `inspectPackages`, `inspectAppOps`, `applyAllowedSetting`, `verifyOperation`, `cancelOperation`, `destroy() = 16777114`).
- `destroy()` terminates the privileged process via `exitProcess(0)`.
- Contains zero Room, Keystore, or UI logic.
