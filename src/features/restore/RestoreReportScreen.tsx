import React, { useEffect, useState } from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  Card,
  ErrorStateView,
  KeyValueRow,
  LoadingStateView,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import { stateprintBridge } from '../../services/stateprintBridge';
import { spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { RestoreReport } from '../../types/stateprint';

type Props = NativeStackScreenProps<RootStackParamList, 'RestoreReport'>;

export function RestoreReportScreen({ route }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const { sessionId } = route.params;
  const [report, setReport] = useState<RestoreReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const load = React.useCallback(async () => {
    setLoading(true);
    setErrorMsg(null);
    try {
      setReport(await stateprintBridge.getRestoreReport(sessionId));
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setLoading(false);
    }
  }, [sessionId]);

  useEffect(() => {
    load();
  }, [load]);

  if (loading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Loading restore audit report..." />
      </ScreenContainer>
    );
  }

  if (errorMsg || !report) {
    return (
      <ScreenContainer>
        <ErrorStateView message={errorMsg ?? 'Report not found'} onRetry={load} />
      </ScreenContainer>
    );
  }

  const tone =
    report.status === 'COMPLETED'
      ? 'success'
      : report.status === 'COMPENSATED' || report.status === 'PARTIALLY_COMPLETED'
        ? 'warning'
        : 'danger';

  return (
    <ScreenContainer>
      <Card>
        <View style={styles.rowBetween}>
          <Text style={[typography.titleMedium, { color: colors.textPrimary, flex: 1 }]}>
            Restore Session
          </Text>
          <StatusBadge label={report.status} tone={tone} />
        </View>
        <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
          {report.summaryMessage}
        </Text>
        <KeyValueRow label="Session ID" value={report.sessionId} mono />
        <KeyValueRow
          label="Safety Snapshot"
          value={report.safetySnapshotId ?? 'Not created'}
          mono
        />
        <KeyValueRow
          label="Started"
          value={new Date(report.startedAt).toLocaleString()}
        />
      </Card>

      <SectionHeader title={`Operations (${report.operations.length})`} />
      {report.operations.map((op) => (
        <Card key={op.operationId}>
          <View style={styles.rowBetween}>
            <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
              {op.label}
            </Text>
            <StatusBadge
              label={op.executionResult}
              tone={op.executionResult === 'VERIFIED' ? 'success' : 'warning'}
            />
          </View>
          <KeyValueRow label="Previous" value={op.previousValue ?? '—'} mono />
          <KeyValueRow label="Target" value={op.targetValue ?? '—'} mono />
          <KeyValueRow label="Verified Final" value={op.finalValue ?? '—'} mono />
          <KeyValueRow label="Verification" value={op.verificationResult} />
          <KeyValueRow label="Compensation" value={op.compensationResult} />
          <KeyValueRow label="Privilege UID" value={String(op.privilegeUid)} mono />
          {op.errorMessage ? (
            <Text style={[typography.caption, { color: colors.danger, marginTop: spacing.xs }]}>
              {op.errorMessage}
            </Text>
          ) : null}
        </Card>
      ))}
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
});
