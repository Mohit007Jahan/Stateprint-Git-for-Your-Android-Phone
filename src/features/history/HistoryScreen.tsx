import React, { useCallback, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { useFocusEffect, type CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { MainTabParamList, RootStackParamList } from '../../app/navigation/types';
import {
  Card,
  EmptyStateView,
  ErrorStateView,
  LoadingStateView,
  ScreenContainer,
  StatusBadge,
  useSafeBottomPadding,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import { useActivitiesQuery, useSnapshotsQuery } from '../../hooks/useStateprintQueries';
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
  const [mode, setMode] = useState<'lineage' | 'audit'>('lineage');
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

  const toggleBar = (
    <View
      style={[
        styles.segmentBar,
        styles.headerGap,
        { backgroundColor: colors.surface, borderColor: colors.border },
      ]}
    >
      {(
        [
          { id: 'lineage', label: `Snapshots (${snapshots.length})` },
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
          renderItem={({ item: snap, index: idx }) => (
            <Pressable
              onPress={() => navigation.navigate('SnapshotDetail', { snapshotId: snap.id })}
              accessibilityRole="button"
              accessibilityLabel={`Open snapshot ${snap.name}`}
              style={styles.itemGap}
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
                  #{snapshots.length - idx} · {snap.id.slice(0, 12)} · parent:{' '}
                  {snap.parentSnapshotId ? snap.parentSnapshotId.slice(0, 12) : snap.parentStatus}
                </Text>
                <Text style={[typography.caption, { color: colors.textMuted, marginTop: spacing.xs }]}>
                  {new Date(snap.createdAt).toLocaleString()}
                  {snap.createdByRestoreSessionId ? ' · Pre-restore safety checkpoint' : ''}
                </Text>
              </Card>
            </Pressable>
          )}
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
  headerGap: { marginBottom: spacing.md },
  itemGap: { marginBottom: spacing.sm },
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
