import { useQuery } from '@tanstack/react-query';
import { stateprintBridge } from '../services/stateprintBridge';

export const queryKeys = {
  runtimeStatus: ['runtimeStatus'] as const,
  capabilities: ['capabilities'] as const,
  extendedTelemetry: ['extendedTelemetry'] as const,
  snapshots: (page = 0, pageSize = 50) => ['snapshots', page, pageSize] as const,
  snapshotDetail: (id: string) => ['snapshot', id] as const,
  activities: (limit = 50) => ['activities', limit] as const,
  interruptedRestores: ['interruptedRestores'] as const,
  diagnostics: ['diagnostics'] as const,
};

export function useRuntimeStatusQuery() {
  return useQuery({
    queryKey: queryKeys.runtimeStatus,
    queryFn: () => stateprintBridge.getRuntimeStatus(),
  });
}

export function useSnapshotsQuery(page = 0, pageSize = 50) {
  return useQuery({
    queryKey: queryKeys.snapshots(page, pageSize),
    queryFn: () => stateprintBridge.listSnapshots(page, pageSize),
  });
}

export function useSnapshotDetailQuery(snapshotId: string) {
  return useQuery({
    queryKey: queryKeys.snapshotDetail(snapshotId),
    queryFn: () => stateprintBridge.getSnapshot(snapshotId),
    enabled: snapshotId.length > 0,
  });
}

export function useActivitiesQuery(limit = 50) {
  return useQuery({
    queryKey: queryKeys.activities(limit),
    queryFn: () => stateprintBridge.getActivityHistory(limit),
  });
}

export function useCapabilitiesQuery(enabled = true) {
  return useQuery({
    queryKey: queryKeys.capabilities,
    queryFn: () => stateprintBridge.getCapabilityReport(),
    enabled,
  });
}

export function useInterruptedRestoresQuery() {
  return useQuery({
    queryKey: queryKeys.interruptedRestores,
    queryFn: () => stateprintBridge.getInterruptedRestoreSessions(),
  });
}

export function useExtendedTelemetryQuery(enabled = true) {
  return useQuery({
    queryKey: queryKeys.extendedTelemetry,
    queryFn: () => stateprintBridge.getExtendedTelemetry(),
    enabled,
  });
}
