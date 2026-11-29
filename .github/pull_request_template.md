## Summary
Describe the changes in this PR and which architectural phase/layer they touch.

## Architecture & Safety Checklist
- [ ] Strict process separation maintained (no Room/Keystore/UI inside `:privileged`; no shell commands in React Native).
- [ ] Any new writable setting is strictly validated in `RestoreAllowlistPolicy` and `SafeOperationRegistry` with read-back verification and rollback support.
- [ ] No sensitive user identifiers (passwords, tokens, private app data, IMEI/SIM/serial) are captured or logged.
- [ ] `npm run typecheck` and `npx jest --ci` pass.
- [ ] `./gradlew testDebugUnitTest compileDebugAndroidTestKotlin` passes.
