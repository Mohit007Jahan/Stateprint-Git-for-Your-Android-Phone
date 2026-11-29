import React, { useEffect, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useQueryClient } from '@tanstack/react-query';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  ErrorStateView,
  LoadingStateView,
  ScreenContainer,
  StatusBadge,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import { queryKeys } from '../../hooks/useStateprintQueries';
import { subscribeCaptureProgress } from '../../services/eventSubscriptions';
import { stateprintBridge } from '../../services/stateprintBridge';
import { spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { CaptureProgressEvent, SnapshotDetail } from '../../types/stateprint';

type Props = NativeStackScreenProps<RootStackParamList, 'CaptureProgress'>;

export function CaptureProgressScreen({ route, navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const queryClient = useQueryClient();
  const { operationId, name, description, categories, selectedAppOpsPackages, tags } =
    route.params;

  const [events, setEvents] = useState<CaptureProgressEvent[]>([]);
  const [result, setResult] = useState<SnapshotDetail | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [running, setRunning] = useState(true);
  const startedRef = React.useRef(false);

  const runCapture = React.useCallback(async () => {
    setRunning(true);
    setErrorMsg(null);
    setResult(null);
    setEvents([]);
    try {
      const detail = await stateprintBridge.createSnapshot({
        operationId,
        name,
        description,
        categories,
        selectedAppOpsPackages,
        tags,
      });
      setResult(detail);
      await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
      await queryClient.invalidateQueries({ queryKey: queryKeys.activities() });
    } catch (err) {
      const norm = normalizeBridgeError(err);
      const detail =
        norm.message && norm.message !== norm.userFriendlyMessage
          ? `\n(${norm.message})`
          : '';
      setErrorMsg(`${norm.userFriendlyMessage}${detail}`);
    } finally {
      setRunning(false);
    }
  }, [categories, description, name, operationId, queryClient, selectedAppOpsPackages, tags]);

  useEffect(() => {
    const unsub = subscribeCaptureProgress((ev) => {
      if (ev.operationId && ev.operationId !== operationId) return;
      setEvents((prev) => {
        const key = `${ev.category}-${ev.status}-${ev.completedSteps}`;
        if (prev.some((p) => `${p.category}-${p.status}-${p.completedSteps}` === key)) {
          return prev;
        }
        return [...prev, ev];
      });
    });
    if (!startedRef.current) {
      startedRef.current = true;
      runCapture();
    }
    return unsub;
  }, [operationId, runCapture]);

  return (
    <ScreenContainer>
      <Card>
        <Text style={[typography.titleMedium, { color: colors.textPrimary }]}>{name}</Text>
        <Text style={[typography.caption, { color: colors.textSecondary, marginTop: spacing.xs }]}>
          Categories: {categories.join(', ')}
        </Text>
      </Card>

      {running ? (
        <>
          <LoadingStateView message="Capturing configuration, hashing, and encrypting payload..." />
          <ActionButton
            title="Cancel Capture"
            variant="danger"
            onPress={() => {
              stateprintBridge.cancelOperation(operationId).catch(() => {});
            }}
          />
        </>
      ) : null}

      {events.map((ev, idx) => (
        <Card key={`${ev.category}-${idx}`}>
          <View style={styles.rowBetween}>
            <Text style={[typography.titleSmall, { color: colors.textPrimary }]}>
              {ev.category}
            </Text>
            <StatusBadge label={ev.status} tone="info" />
          </View>
          <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
            {ev.message} ({ev.completedSteps}/{ev.totalSteps})
          </Text>
        </Card>
      ))}

      {errorMsg ? (
        <ErrorStateView message={errorMsg} onRetry={runCapture} />
      ) : null}

      {result ? (
        <Card>
          <View style={styles.rowBetween}>
            <Text style={[typography.titleMedium, { color: colors.textPrimary }]}>
              Capture Report
            </Text>
            <StatusBadge
              label={result.snapshot.complete ? 'COMPLETE' : 'INCOMPLETE'}
              tone={result.snapshot.complete ? 'success' : 'warning'}
            />
          </View>
          {result.snapshot.categoryCoverage.map((cov) => (
            <View key={cov.category} style={styles.covRow}>
              <Text style={[typography.body, { color: colors.textPrimary }]}>
                {cov.category} ({cov.recordCount} records)
              </Text>
              <StatusBadge
                label={cov.captureStatus}
                tone={cov.captureStatus === 'CAPTURED' ? 'success' : 'warning'}
              />
            </View>
          ))}
          <ActionButton
            title="View Snapshot Details"
            style={styles.mtMd}
            onPress={() =>
              navigation.replace('SnapshotDetail', {
                snapshotId: result.snapshot.id,
              })
            }
          />
        </Card>
      ) : null}
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  covRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginTop: spacing.sm,
  },
  mtMd: { marginTop: spacing.md },
});
