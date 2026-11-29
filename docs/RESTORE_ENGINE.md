# Stateprint — Safe Restore Engine Specification

## 1. MVP Restore Allowlist
Only the 5 explicitly verified settings in `RestoreAllowlistPolicy` can be modified:
1. `settings.global.window_animation_scale` (`[0.0, 10.0]`)
2. `settings.global.transition_animation_scale` (`[0.0, 10.0]`)
3. `settings.global.animator_duration_scale` (`[0.0, 10.0]`)
4. `settings.system.screen_off_timeout` (`[5000, 1800000]` ms)
5. `settings.system.font_scale` (`[0.5, 2.0]`)

AppOps remain strictly read-only. Package disabling, uninstalling, and clearing app data are blocked.

## 2. Mandatory Safety Guarantees
1. **Plan & Explicit Confirmation:** `RestorePlanner` issues a one-time `planId` + `confirmationToken`. Unconfirmed execution requests are rejected.
2. **Pre-Restore Safety Snapshot:** `RestoreExecutor` captures and verifies an encrypted `SYSTEM_SETTINGS` safety snapshot before modifying any setting. If safety snapshot creation fails or is incomplete, restore aborts before touching the device.
3. **Optimistic Concurrency:** Both `RestoreExecutor` and `SystemSettingsBackend` re-read the live setting value immediately prior to write and abort with `CONCURRENT_MODIFICATION` if it changed since planning.
4. **Read-Back Verification:** Every write is followed immediately by `verifyOperation`, reading back the setting and comparing normalized values.
5. **Compensation Rollback & Recovery:** On later failure, completed writes are rolled back in reverse order with read-back verification (`CompensationManager`). Incomplete rollbacks report `COMPENSATION_FAILED` / `ROLLBACK_INCOMPLETE`. Binder disconnection halts execution and leaves `RECOVERY_REQUIRED` persisted for next-launch recovery inspection.
