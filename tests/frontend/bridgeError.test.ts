import { ERROR_MESSAGES, normalizeBridgeError } from '../../src/constants/errors';
import {
  clearRecordedProblems,
  formatProblemReport,
  mergeProblems,
  recordProblem,
} from '../../src/services/diagnosticsRecorder';

describe('Stateprint bridge error normalization', () => {
  it('maps known machine error codes to user-friendly guidance', () => {
    const mapped = normalizeBridgeError({
      code: 'SHIZUKU_PERMISSION_DENIED',
      message: 'User denied Shizuku dialog',
    });

    expect(mapped.code).toBe('SHIZUKU_PERMISSION_DENIED');
    expect(mapped.message).toBe('User denied Shizuku dialog');
    expect(mapped.userFriendlyMessage).toBe(ERROR_MESSAGES.SHIZUKU_PERMISSION_DENIED);
  });

  it('falls back safely on unknown error objects', () => {
    const mapped = normalizeBridgeError(new Error('Unexpected native fault'));
    expect(mapped.code).toBe('OPERATION_FAILED');
    expect(mapped.message).toBe('Unexpected native fault');
  });

  it('records, merges, formats, and clears problem reports with password redaction', () => {
    clearRecordedProblems();
    recordProblem({
      source: 'Bridge:createSnapshot',
      code: 'ENCRYPTION_ERROR',
      message: 'Failed with password=supersecret',
    });
    const merged = mergeProblems([
      {
        timestamp: Date.now() + 1000,
        level: 'CRASH',
        source: 'UncaughtNative',
        code: 'UNCAUGHT_EXCEPTION',
        message: 'Native boom',
      },
    ]);
    expect(merged.length).toBe(2);
    const formatted = formatProblemReport({ problems: merged });
    expect(formatted).toContain('[NATIVE/CRASH]');
    expect(formatted).toContain('password=[REDACTED]');
    expect(formatted).not.toContain('supersecret');
    clearRecordedProblems();
  });
});
