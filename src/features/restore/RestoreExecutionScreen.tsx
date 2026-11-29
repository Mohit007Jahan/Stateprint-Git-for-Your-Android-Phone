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
import { subscribeRestoreProgress } from '../../services/eventSubscriptions';
import { stateprintBridge } from '../../services/stateprintBridge';
import { spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { RestoreProgressEvent, RestoreReport } from '../../types/stateprint';

type Props = NativeStackScreenProps<RootStackParamList, 'RestoreExecution'>;

export function RestoreExecutionScreen({ route, navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const queryClient = useQueryClient();
  const { planId, confirmationToken, targetSnapshotName } = route.params;

  const [events, setEvents] = useState<RestoreProgressEvent[]>([]);
  const [report, setReport] = useState<RestoreReport | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [executing, setExecuting] = useState(true);

  useEffect(() => {
    const unsub = subscribeRestoreProgress((ev) => {
      setEvents((prev) => [...prev, ev]);
    });
    stateprintBridge
      .executeRestore(planId, confirmationToken)
      .then(async (res) => {
        setReport(res);
        await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
        await queryClient.invalidateQueries({ queryKey: queryKeys.activities() });
        await queryClient.invalidateQueries({ queryKey: queryKeys.interruptedRestores });
      })
      .catch((err) => {
        setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
      })
      .finally(() => setExecuting(false));

    return unsub;
  }, [confirmationToken, planId, queryClient]);

  return (
    <ScreenContainer>
      <Card>
        <Text style={[typography.titleMedium, { color: colors.textPrimary }]}>
          Restoring: {targetSnapshotName}
        </Text>
        <Text style={[typography.caption, { color: colors.textSecondary, marginTop: spacing.xs }]}>
          Plan ID: {planId}
        </Text>
      </Card>

      {executing ? (
        <LoadingStateView message="Creating safety snapshot, checking concurrency, writing and verifying..." />
      ) : null}

      {events.map((ev, idx) => (
        <Card key={`${ev.operationId}-${idx}`}>
          <View style={styles.rowBetween}>
            <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
              {ev.settingKey}
            </Text>
            <StatusBadge label={ev.status} tone="info" />
          </View>
          <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
            {ev.message} ({ev.completedCount}/{ev.totalCount})
          </Text>
        </Card>
      ))}

      {errorMsg ? <ErrorStateView message={errorMsg} /> : null}

      {report ? (
        <ActionButton
          title="View Verified Restore Report"
          onPress={() =>
            navigation.replace('RestoreReport', { sessionId: report.sessionId })
          }
        />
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
});
