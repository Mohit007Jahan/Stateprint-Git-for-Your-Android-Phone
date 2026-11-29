import { useEffect, useState } from 'react';
import { Share } from 'react-native';
import type {
  CapabilityReport,
  DiagnosticsReport,
  NativeDiagnosticEvent,
  RuntimeStatus,
} from '../types/stateprint';

export interface ProblemLogEntry {
  readonly id: string;
  readonly timestamp: number;
  readonly level: 'ERROR' | 'CRASH' | 'WARN';
  readonly origin: 'JS' | 'NATIVE';
  readonly source: string;
  readonly code: string;
  readonly message: string;
  readonly stackTrace?: string | null;
}

const MAX_JS_PROBLEMS = 150;
let jsProblems: ProblemLogEntry[] = [];
let clearedBeforeTs = 0;
let seq = 0;
const listeners = new Set<() => void>();
let globalHandlerInstalled = false;

function sanitizeText(input: string): string {
  return input
    .replace(/password\s*[:=]\s*\S+/gi, 'password=[REDACTED]')
    .replace(/token\s*[:=]\s*\S+/gi, 'token=[REDACTED]');
}

function notify() {
  listeners.forEach((fn) => fn());
}

export function recordProblem(entry: {
  readonly level?: 'ERROR' | 'CRASH' | 'WARN';
  readonly source: string;
  readonly code: string;
  readonly message: string;
  readonly stackTrace?: string | null;
}): void {
  seq += 1;
  const item: ProblemLogEntry = {
    id: `js-${Date.now()}-${seq}`,
    timestamp: Date.now(),
    level: entry.level ?? 'ERROR',
    origin: 'JS',
    source: entry.source.slice(0, 80),
    code: entry.code.slice(0, 64),
    message: sanitizeText(entry.message).slice(0, 800),
    stackTrace: entry.stackTrace ? sanitizeText(entry.stackTrace).slice(0, 1800) : null,
  };
  jsProblems = [item, ...jsProblems].slice(0, MAX_JS_PROBLEMS);
  notify();
}

export function getJsProblems(): readonly ProblemLogEntry[] {
  return jsProblems;
}

export function clearRecordedProblems(): void {
  clearedBeforeTs = Date.now();
  jsProblems = [];
  notify();
}

export function useJsProblems(): readonly ProblemLogEntry[] {
  const [items, setItems] = useState<readonly ProblemLogEntry[]>(jsProblems);
  useEffect(() => {
    setItems(jsProblems);
    const listener = () => setItems(jsProblems);
    listeners.add(listener);
    return () => {
      listeners.delete(listener);
    };
  }, []);
  return items;
}

export function installGlobalJsErrorRecorder(): void {
  if (globalHandlerInstalled) return;
  globalHandlerInstalled = true;
  const g = globalThis as {
    ErrorUtils?: {
      getGlobalHandler?: () => ((error: Error, isFatal?: boolean) => void) | undefined;
      setGlobalHandler?: (handler: (error: Error, isFatal?: boolean) => void) => void;
    };
  };
  const errorUtils = g.ErrorUtils;
  if (!errorUtils?.setGlobalHandler) return;
  const prev = errorUtils.getGlobalHandler?.();
  errorUtils.setGlobalHandler((error: Error, isFatal?: boolean) => {
    recordProblem({
      level: isFatal ? 'CRASH' : 'ERROR',
      source: 'GlobalJS',
      code: isFatal ? 'FATAL_JS_ERROR' : 'UNHANDLED_JS_ERROR',
      message: error?.message || String(error),
      stackTrace: error?.stack ?? null,
    });
    if (prev) {
      prev(error, isFatal);
    }
  });
}

export function mergeProblems(
  nativeEvents: readonly NativeDiagnosticEvent[] | undefined,
  localJsEvents: readonly ProblemLogEntry[] = jsProblems,
): readonly ProblemLogEntry[] {
  const nativeMapped: ProblemLogEntry[] = (nativeEvents ?? [])
    .filter((ev) => ev.timestamp > clearedBeforeTs)
    .map((ev, idx) => ({
      id: `nat-${ev.timestamp}-${idx}`,
      timestamp: ev.timestamp,
      level:
        ev.level === 'CRASH'
          ? 'CRASH'
          : ev.level === 'WARN'
            ? 'WARN'
            : 'ERROR',
      origin: 'NATIVE',
      source: ev.source,
      code: ev.code,
      message: ev.message,
      stackTrace: ev.stackTrace ?? null,
    }));
  return [...localJsEvents, ...nativeMapped].sort(
    (a, b) => b.timestamp - a.timestamp,
  );
}

export function formatProblemReport(params: {
  readonly runtime?: RuntimeStatus | null;
  readonly diagnostics?: DiagnosticsReport | null;
  readonly capabilities?: CapabilityReport | null;
  readonly problems: readonly ProblemLogEntry[];
}): string {
  const { runtime, diagnostics, capabilities, problems } = params;
  const lines: string[] = [
    '=== STATEPRINT DIAGNOSTIC & PROBLEM REPORT ===',
    `Generated: ${new Date().toISOString()}`,
    `App: ${runtime?.appVersion ?? diagnostics?.appVersion ?? 'unknown'} (${runtime?.applicationId ?? 'dev.stateprint.android'})`,
    `Device: ${runtime?.deviceProfile.manufacturer ?? ''} ${runtime?.deviceProfile.model ?? ''} · Android ${runtime?.deviceProfile.androidRelease ?? '?'} (API ${runtime?.deviceProfile.sdkLevel ?? diagnostics?.sdkLevel ?? '?'})`,
    `Process UID: ${diagnostics?.processUid ?? '?'} | Keystore: ${diagnostics ? (diagnostics.keystoreAvailable ? 'Available' : 'UNAVAILABLE') : 'Unknown'} | DB v${diagnostics?.databaseSchemaVersion ?? '?'} | Snapshots: ${diagnostics?.snapshotCount ?? '?'} | Interrupted Restores: ${diagnostics?.interruptedRestoreCount ?? '?'}`,
    '',
    '--- SHIZUKU BRIDGE ---',
    runtime
      ? `State=${runtime.shizuku.state}, Installed=${runtime.shizuku.installed}, Running=${runtime.shizuku.running}, Binder=${runtime.shizuku.binderConnected}, Permission=${runtime.shizuku.permissionGranted}, UID=${runtime.shizuku.executionUid}, Identity=${runtime.shizuku.identity}, Server=v${runtime.shizuku.serverVersion}, ServiceReady=${runtime.shizuku.serviceReady}`
      : 'Runtime status unavailable',
  ];
  if (runtime?.shizuku.lastErrorCode || runtime?.shizuku.lastErrorMessage) {
    lines.push(
      `LastShizukuError: [${runtime.shizuku.lastErrorCode ?? 'NONE'}] ${runtime.shizuku.lastErrorMessage ?? ''}`,
    );
  }
  if (capabilities) {
    lines.push('', '--- CAPABILITIES ---');
    capabilities.capabilities.forEach((cap) => {
      lines.push(
        `${cap.id}: avail=${cap.available}, rw=${cap.writable}, reason=${cap.reason}`,
      );
    });
  }
  lines.push('', `--- RECORDED PROBLEMS (${problems.length}) ---`);
  if (problems.length === 0) {
    lines.push('No errors, bridge failures, or crashes recorded.');
  } else {
    problems.forEach((p, i) => {
      lines.push(
        `#${i + 1} [${new Date(p.timestamp).toISOString()}] [${p.origin}/${p.level}] ${p.source} (${p.code}): ${p.message}`,
      );
      if (p.stackTrace) {
        lines.push(`Stack:\n${p.stackTrace}`);
      }
    });
  }
  return lines.join('\n');
}

export async function shareQuickProblemReport(extraContext?: string): Promise<void> {
  const problems = getJsProblems();
  const base = formatProblemReport({ problems });
  const text = extraContext ? `${extraContext}\n\n${base}` : base;
  await Share.share({
    title: 'Stateprint Problem Report',
    message: text,
  }).catch(() => {});
}
