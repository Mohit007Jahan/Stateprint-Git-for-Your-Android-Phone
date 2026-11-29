import React, { useCallback, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { useFocusEffect, type CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useQueryClient } from '@tanstack/react-query';
import type { MainTabParamList, RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  EmptyStateView,
  ErrorStateView,
  LoadingStateView,
  ScreenContainer,
  StatusBadge,
  useSafeBottomPadding,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import {
  queryKeys,
  useActivitiesQuery,
  useSnapshotsQuery,
} from '../../hooks/useStateprintQueries';
import { stateprintBridge } from '../../services/stateprintBridge';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { ActivityRecord, SnapshotSummary } from '../../types/stateprint';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'History'>,
  NativeStackScreenProps<RootStackParamList>
>;

export function HistoryScreen({ navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const bottomPad = useSafeBottomPadding(spacing.xl);
  const queryClient = useQueryClient();
  const [mode, setMode] = useState<'lineage' | 'audit'>('lineage');
  const [pruning, setPruning] = useState(false);
  const [pruneMessage, setPruneMessage] = useState<string | null>(null);
  const snapshotsQuery = useSnapshotsQuery(0, 100);
  const activitiesQuery = useActivitiesQuery(100);

  const onFocusRef = React.useRef<() => void>(() => {});
  onFocusRef.current = () => {
    snapshotsQuery.refetch();
    activitiesQuery.refetch();
  };

  useFocusEffect(
    useCallback(() => {
      onFocusRef.current();
    }, []),
  );

  if (snapshotsQuery.isLoading || activitiesQuery.isLoading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Loading snapshot lineage and audit history..." />
      </ScreenContainer>
    );
  }

  if (snapshotsQuery.isError) {
    return (
      <ScreenContainer>
        <ErrorStateView
          message={normalizeBridgeError(snapshotsQuery.error).userFriendlyMessage}
          onRetry={() => snapshotsQuery.refetch()}
        />
      </ScreenContainer>
    );
  }

  const snapshots = snapshotsQuery.data?.items ?? [];
  const activities = activitiesQuery.data?.items ?? [];
  const safetyCount = snapshots.filter((s) => Boolean(s.createdByRestoreSessionId)).length;

  const handlePruneSafety = async () => {
    setPruning(true);
    setPruneMessage(null);
    try {
      const res = await stateprintBridge.pruneSafetySnapshots(3);
      setPruneMessage(
        res.prunedCount > 0
          ? `Pruned ${res.prunedCount} older pre-restore safety snapshot(s).`
          : 'No older safety snapshots needed pruning.',
      );
      await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
      await queryClient.invalidateQueries({ queryKey: queryKeys.activities() });
    } catch (err) {
      setPruneMessage(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setPruning(false);
    }
  };

  const toggleBar = (
    <View style={styles.headerBlock}>
      <View
        style={[
          styles.segmentBar,
          { backgroundColor: colors.surface, borderColor: colors.border },
        ]}
      >
        {(
          [
            { id: 'lineage', label: `Commit Tree (${snapshots.length})` },
            { id: 'audit', label: `Audit Log (${activities.length})` },
          ] as const
        ).map((item) => {
          const active = mode === item.id;
          return (
            <Pressable
              key={item.id}
              onPress={() => setMode(item.id)}
              style={[
                styles.segmentItem,
                { backgroundColor: active ? colors.accent : 'transparent' },
              ]}
            >
              <Text
                style={[
                  typography.caption,
                  {
                    color: active ? colors.accentText : colors.textSecondary,
                    fontWeight: active ? '700' : '600',
                  },
                ]}
              >
                {item.label}
              </Text>
            </Pressable>
          );
        })}
      </View>

      {mode === 'lineage' && safetyCount > 3 ? (
        <ActionButton
          title={pruning ? 'Pruning...' : `Prune Older Safety Snapshots (${safetyCount - 3})`}
          variant="secondary"
          disabled={pruning}
          onPress={handlePruneSafety}
        />
      ) : null}
      {pruneMessage ? (
        <Text style={[typography.caption, { color: colors.accent }]}>{pruneMessage}</Text>
      ) : null}
    </View>
  );

  if (mode === 'lineage') {
    return (
      <ScreenContainer scrollable={false}>
        <FlatList<SnapshotSummary>
          data={snapshots}
          keyExtractor={(item) => item.id}
          initialNumToRender={16}
          maxToRenderPerBatch={20}
          contentContainerStyle={[styles.listContent, { paddingBottom: bottomPad }]}
          ListHeaderComponent={toggleBar}
          ListEmptyComponent={
            <EmptyStateView
              title="No snapshots recorded yet"
              description="Create your first configuration snapshot to begin building a verifiable device history."
              actionTitle="Create Snapshot"
              onAction={() => navigation.navigate('CreateSnapshot')}
            />
          }
          renderItem={({ item: snap, index: idx }) => {
            const isSafety = Boolean(snap.createdByRestoreSessionId);
            const hasMoreBelow = idx < snapshots.length - 1;
            return (
              <View style={styles.graphRow}>
                {/* Visual Git Commit Rail */}
                <View style={styles.railCol}>
                  <View
                    style={[
                      styles.railLine,
                      { backgroundColor: idx === 0 ? 'transparent' : colors.borderStrong },
                    ]}
                  />
                  <View
                    style={[
                      styles.commitDot,
                      {
                        backgroundColor: isSafety ? colors.warning : colors.accent,
                        borderColor: colors.surface,
                      },
                    ]}
                  />
                  <View
                    style={[
                      styles.railLine,
                      styles.railLineFlex,
                      { backgroundColor: hasMoreBelow ? colors.borderStrong : 'transparent' },
                    ]}
                  />
                </View>

                <Pressable
                  onPress={() => navigation.navigate('SnapshotDetail', { snapshotId: snap.id })}
                  accessibilityRole="button"
                  accessibilityLabel={`Open snapshot ${snap.name}`}
                  style={styles.graphCardWrap}
                >
                  <Card>
                    <View style={styles.rowBetween}>
                      <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                        {snap.name}
                      </Text>
                      <StatusBadge
                        label={snap.complete ? 'COMPLETE' : 'INCOMPLETE'}
                        tone={snap.complete ? 'success' : 'warning'}
                      />
                    </View>
                    <Text
                      style={[
                        typography.caption,
                        { color: colors.textSecondary, marginTop: spacing.xs, fontFamily: typography.monoFamily },
                      ]}
                    >
                      #{snapshots.length - idx} · {snap.id.slice(0, 12)} ↳{' '}
                      {snap.parentSnapshotId ? snap.parentSnapshotId.slice(0, 12) : snap.parentStatus}
                    </Text>
                    <Text style={[typography.caption, { color: colors.textMuted, marginTop: 2 }]}>
                      {new Date(snap.createdAt).toLocaleString()}
                      {isSafety ? ' · Safety checkpoint' : ''}
                    </Text>
                    <View style={styles.commitActions}>
                      <Pressable
                        onPress={() =>
                          navigation.navigate('Compare', {
                            snapshotAId: snap.id,
                            snapshotBId: 'LIVE_DEVICE',
                          })
                        }
                        style={[styles.miniPill, { borderColor: colors.borderStrong, backgroundColor: colors.surfaceElevated }]}
                      >
                        <Text style={[typography.caption, { color: colors.accent }]}>
                          Compare Live
                        </Text>
                      </Pressable>
                    </View>
                  </Card>
                </Pressable>
              </View>
            );
          }}
        />
      </ScreenContainer>
    );
  }

  return (
    <ScreenContainer scrollable={false}>
      <FlatList<ActivityRecord>
        data={activities}
        keyExtractor={(item) => item.id}
        initialNumToRender={18}
        maxToRenderPerBatch={20}
        contentContainerStyle={[styles.listContent, { paddingBottom: bottomPad }]}
        ListHeaderComponent={toggleBar}
        ListEmptyComponent={
          <EmptyStateView
            title="No historical operations"
            description="Snapshot captures, renames, restores, exports, and imports will appear here."
          />
        }
        renderItem={({ item: act }) => (
          <View style={styles.itemGap}>
            <Card>
              <View style={styles.rowBetween}>
                <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                  {act.title}
                </Text>
                <StatusBadge label={act.status} tone="info" />
              </View>
              <Text style={[typography.caption, { color: colors.textSecondary, marginTop: spacing.xs }]}>
                {act.type} · {new Date(act.timestamp).toLocaleString()}
              </Text>
              {act.details ? (
                <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
                  {act.details}
                </Text>
              ) : null}
            </Card>
          </View>
        )}
      />
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  listContent: { padding: spacing.md },
  headerBlock: { gap: spacing.sm, marginBottom: spacing.md },
  itemGap: { marginBottom: spacing.sm },
  graphRow: {
    flexDirection: 'row',
    alignItems: 'stretch',
  },
  railCol: {
    width: 24,
    alignItems: 'center',
  },
  railLine: {
    width: 2,
    height: 18,
  },
  railLineFlex: {
    flex: 1,
  },
  commitDot: {
    width: 12,
    height: 12,
    borderRadius: 99,
    borderWidth: 2,
  },
  graphCardWrap: {
    flex: 1,
    paddingBottom: spacing.sm,
    paddingLeft: spacing.xs,
  },
  commitActions: {
    flexDirection: 'row',
    gap: spacing.xs,
    marginTop: spacing.sm,
  },
  miniPill: {
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm + 2,
    paddingVertical: 4,
  },
  segmentBar: {
    flexDirection: 'row',
    borderRadius: radius.pill,
    borderWidth: 1,
    padding: 4,
    gap: 4,
  },
  segmentItem: {
    flex: 1,
    borderRadius: radius.pill,
    paddingVertical: 10,
    alignItems: 'center',
    justifyContent: 'center',
  },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
});
