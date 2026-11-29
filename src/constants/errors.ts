import type { StateprintBridgeError, StateprintErrorCode } from '../types/stateprint';

export const ERROR_MESSAGES: Record<StateprintErrorCode, string> = {
  SHIZUKU_NOT_INSTALLED:
    'Shizuku is not installed on this device. Install Shizuku to unlock privileged inspection and restore.',
  SHIZUKU_NOT_RUNNING:
    'Shizuku is installed but not running. Start Shizuku via Wireless Debugging or root, then refresh.',
  SHIZUKU_PERMISSION_DENIED:
    'Shizuku permission was denied. Grant Stateprint access in the Shizuku permission prompt or Shizuku app.',
  SHIZUKU_BINDER_DEAD:
    'The Shizuku Binder connection was lost. Reconnect to Shizuku before continuing privileged operations.',
  USER_SERVICE_UNAVAILABLE:
    'The Stateprint privileged UserService is not connected. Tap Connect Service on the Connection screen.',
  PRIVILEGE_INSUFFICIENT:
    'Your current Shizuku execution identity does not have permission for this operation.',
  CAPABILITY_UNAVAILABLE:
    'This capability is unavailable or unsupported on the current device configuration.',
  UNSUPPORTED_ANDROID_VERSION:
    'This operation is not supported on your current Android API level.',
  OEM_RESTRICTION:
    'This manufacturer or system configuration restricts the requested operation.',
  INVALID_ARGUMENT:
    'An invalid input value or identifier was rejected by validation.',
  VALIDATION_FAILED:
    'Data validation failed before executing the operation.',
  CONCURRENT_MODIFICATION:
    'A setting changed on the device after the restore plan was built. Rebuild the plan before applying.',
  OPERATION_TIMEOUT:
    'The privileged operation timed out without completing safely.',
  OPERATION_FAILED:
    'The operation could not be completed. Review the details and diagnostics.',
  VERIFICATION_FAILED:
    'Read-back verification showed the device value did not match the expected restored value.',
  ENCRYPTION_ERROR:
    'Encryption or Android Keystore access failed. Existing encrypted data has not been deleted.',
  DATABASE_ERROR:
    'Local snapshot database operation failed.',
  IMPORT_INVALID:
    'The archive failed structure, schema, password, or integrity verification.',
  RESTORE_INTERRUPTED:
    'The restore session was interrupted before completion. Check the recovery report.',
  ROLLBACK_INCOMPLETE:
    'Compensation rollback restored only part of the modified settings. Inspect the final verified state.',
};

const KNOWN_CODES = new Set<string>(Object.keys(ERROR_MESSAGES));

export function normalizeBridgeError(err: unknown): StateprintBridgeError {
  if (typeof err === 'object' && err !== null) {
    const record = err as { code?: unknown; message?: unknown };
    const rawCode = typeof record.code === 'string' ? record.code : 'OPERATION_FAILED';
    const code: StateprintErrorCode = KNOWN_CODES.has(rawCode)
      ? (rawCode as StateprintErrorCode)
      : 'OPERATION_FAILED';
    const message =
      typeof record.message === 'string' && record.message.length > 0
        ? record.message
        : ERROR_MESSAGES[code];
    return {
      code,
      message,
      userFriendlyMessage: ERROR_MESSAGES[code],
    };
  }
  const fallbackMessage =
    err instanceof Error ? err.message : 'Unexpected bridge error.';
  return {
    code: 'OPERATION_FAILED',
    message: fallbackMessage,
    userFriendlyMessage: ERROR_MESSAGES.OPERATION_FAILED,
  };
}
