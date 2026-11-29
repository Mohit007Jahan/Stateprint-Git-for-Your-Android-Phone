import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { useFocusEffect, type CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { MainTabParamList, RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  EmptyStateView,
  ErrorStateView,
  LoadingStateView,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
  useSafeBottomPadding,
  type BadgeTone,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import { useSnapshotsQuery } from '../../hooks/useStateprintQueries';
import { stateprintBridge } from '../../services/stateprintBridge';
import { useAppStore } from '../../stores/useAppStore';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type {
  ComparisonReport,
  DiffChangeType,
  DiffEntry,
  SnapshotCategory,
} from '../../types/stateprint';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'Compare'>,
  NativeStackScreenProps<RootStackParamList>
>;

function toneForDiff(changeType: DiffChangeType): BadgeTone {
  switch (changeType) {
    case 'MODIFIED':
      return 'warning';
    case 'ADDED':
      return 'success';
    case 'REMOVED':
      return 'danger';
    case 'UNCHANGED':
      return 'neutral';
    case 'UNSUPPORTED':
    case 'UNKNOWN':
    case 'NOT_CAPTURED':
      return 'info';
  }
}

export function CompareScreen({ route, navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const bottomPad = useSafeBottomPadding(spacing.xl);
  const snapshotsQuery = useSnapshotsQuery(0, 100);
  const { selectedCompareAId, selectedCompareBId, setComparePair } = useAppStore();

  const onFocusRef = React.useRef<() => void>(() => {});
  onFocusRef.current = () => {
    snapshotsQuery.refetch();
  };

  useFocusEffect(
    useCallback(() => {
      onFocusRef.current();
    }, []),
  );

  const [snapshotAId, setSnapshotAId] = useState<string | null>(
    route.params?.snapshotAId ?? selectedCompareAId,
  );
  const [snapshotBId, setSnapshotBId] = useState<string | null>(
    route.params?.snapshotBId ?? selectedCompareBId,
  );
  const [categoryFilter, setCategoryFilter] = useState<SnapshotCategory | 'ALL'>('ALL');
  const [changeFilter, setChangeFilter] = useState<DiffChangeType | 'CHANGES_ONLY' | 'ALL'>(
    'CHANGES_ONLY',
  );
  const [searchQuery, setSearchQuery] = useState('');
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const [report, setReport] = useState<ComparisonReport | null>(null);
  const [comparing, setComparing] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    if (route.params?.snapshotAId) setSnapshotAId(route.params.snapshotAId);
    if (route.params?.snapshotBId) setSnapshotBId(route.params.snapshotBId);
  }, [route.params?.snapshotAId, route.params?.snapshotBId]);

  const snapshots = snapshotsQuery.data?.items ?? [];

  const runComparison = async () => {
    if (!snapshotAId || !snapshotBId) {
      setErrorMsg('Select both Snapshot A (baseline) and Snapshot B (target).');
      return;
    }
    setComparing(true);
    setErrorMsg(null);
    setComparePair(snapshotAId, snapshotBId);
    try {
      const res = await stateprintBridge.compareSnapshots(snapshotAId, snapshotBId);
      setReport(res);
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setComparing(false);
    }
  };

  const filteredEntries = useMemo(() => {
    if (!report) return [] as readonly DiffEntry[];
    const q = searchQuery.trim().toLowerCase();
    return report.entries.filter((e) => {
      if (categoryFilter !== 'ALL' && e.category !== categoryFilter) return false;
      if (changeFilter === 'CHANGES_ONLY' && e.changeType === 'UNCHANGED') return false;
      if (
        changeFilter !== 'ALL' &&
        changeFilter !== 'CHANGES_ONLY' &&
        e.changeType !== changeFilter
      ) {
        return false;
      }
      if (
        q.length > 0 &&
        !e.label.toLowerCase().includes(q) &&
        !e.recordIdentifier.toLowerCase().includes(q)
      ) {
        return false;
      }
      return true;
    });
  }, [categoryFilter, changeFilter, report, searchQuery]);

  if (snapshotsQuery.isLoading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Loading snapshots for comparison..." />
      </ScreenContainer>
    );
  }

  if (snapshots.length < 2) {
    return (
      <ScreenContainer>
        <EmptyStateView
          title="Need at least two snapshots"
          description="Create two snapshots (for example, before and after modifying a setting) to compare configurations."
          actionTitle="Create Snapshot"
          onAction={() => navigation.navigate('CreateSnapshot')}
        />
      </ScreenContainer>
    );
  }

  const headerComponent = (
    <View style={styles.headerBlock}>
      <SectionHeader title="Select Snapshots" />
      <Card>
        <Text style={[typography.label, { color: colors.textMuted }]}>
          SNAPSHOT A (OLDER / BASELINE)
        </Text>
        <View style={styles.chipWrap}>
          {snapshots.map((s) => {
            const active = snapshotAId === s.id;
            return (
              <Pressable
                key={`a-${s.id}`}
                onPress={() => setSnapshotAId(s.id)}
                style={[
                  styles.chip,
                  {
                    borderColor: active ? colors.accent : colors.border,
                    backgroundColor: active ? colors.accentSubtle : colors.surfaceElevated,
                  },
                ]}
              >
                <Text
                  style={[
                    typography.caption,
                    { color: active ? colors.accent : colors.textPrimary },
                  ]}
                >
                  {s.name}
                </Text>
              </Pressable>
            );
          })}
        </View>

        <Text style={[typography.label, { color: colors.textMuted, marginTop: spacing.md }]}>
          SNAPSHOT B (NEWER / CURRENT)
        </Text>
        <View style={styles.chipWrap}>
          {snapshots.map((s) => {
            const active = snapshotBId === s.id;
            return (
              <Pressable
                key={`b-${s.id}`}
                onPress={() => setSnapshotBId(s.id)}
                style={[
                  styles.chip,
                  {
                    borderColor: active ? colors.accent : colors.border,
                    backgroundColor: active ? colors.accentSubtle : colors.surfaceElevated,
                  },
                ]}
              >
                <Text
                  style={[
                    typography.caption,
                    { color: active ? colors.accent : colors.textPrimary },
                  ]}
                >
                  {s.name}
                </Text>
              </Pressable>
            );
          })}
        </View>

        <ActionButton
          title={comparing ? 'Comparing...' : 'Compare Snapshots'}
          disabled={comparing || !snapshotAId || !snapshotBId}
          onPress={runComparison}
          style={styles.mtMd}
        />
      </Card>

      {errorMsg ? <ErrorStateView message={errorMsg} /> : null}

      {report ? (
        <>
          <Card>
            <View style={styles.rowBetween}>
              <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                {report.snapshotAName} → {report.snapshotBName}
              </Text>
              <StatusBadge
                label={report.identical ? 'IDENTICAL' : 'DIFFERENCES FOUND'}
                tone={report.identical ? 'success' : 'warning'}
              />
            </View>
            <Text style={[typography.caption, { color: colors.textSecondary, marginTop: spacing.xs }]}>
              Modified: {report.summary.modified} · Added: {report.summary.added} · Removed:{' '}
              {report.summary.removed} · Unchanged: {report.summary.unchanged} · Unsupported:{' '}
              {report.summary.unsupported}
            </Text>
          </Card>

          <Card>
            <TextInput
              value={searchQuery}
              onChangeText={setSearchQuery}
              placeholder="Search setting or package..."
              placeholderTextColor={colors.textMuted}
              style={[
                styles.input,
                {
                  color: colors.textPrimary,
                  borderColor: colors.borderStrong,
                  backgroundColor: colors.surfaceElevated,
                },
              ]}
            />
            <View style={styles.chipWrap}>
              {(['ALL', 'SYSTEM_SETTINGS', 'PACKAGES', 'APP_OPS'] as const).map((cat) => (
                <Pressable
                  key={cat}
                  onPress={() => setCategoryFilter(cat)}
                  style={[
                    styles.chip,
                    {
                      borderColor: categoryFilter === cat ? colors.accent : colors.border,
                      backgroundColor:
                        categoryFilter === cat ? colors.accentSubtle : colors.surfaceElevated,
                    },
                  ]}
                >
                  <Text
                    style={[
                      typography.caption,
                      { color: categoryFilter === cat ? colors.accent : colors.textPrimary },
                    ]}
                  >
                    {cat}
                  </Text>
                </Pressable>
              ))}
            </View>
            <View style={styles.chipWrap}>
              {(['CHANGES_ONLY', 'ALL', 'MODIFIED', 'ADDED', 'REMOVED', 'UNSUPPORTED'] as const).map(
                (ct) => (
                  <Pressable
                    key={ct}
                    onPress={() => setChangeFilter(ct)}
                    style={[
                      styles.chip,
                      {
                        borderColor: changeFilter === ct ? colors.accent : colors.border,
                        backgroundColor:
                          changeFilter === ct ? colors.accentSubtle : colors.surfaceElevated,
                      },
                    ]}
                  >
                    <Text
                      style={[
                        typography.caption,
                        { color: changeFilter === ct ? colors.accent : colors.textPrimary },
                      ]}
                    >
                      {ct}
                    </Text>
                  </Pressable>
                ),
              )}
            </View>
          </Card>
        </>
      ) : null}
    </View>
  );

  return (
    <ScreenContainer scrollable={false}>
      <FlatList
        data={filteredEntries}
        keyExtractor={(item) => item.id}
        initialNumToRender={16}
        maxToRenderPerBatch={20}
        windowSize={7}
        contentContainerStyle={[styles.listContent, { paddingBottom: bottomPad }]}
        ListHeaderComponent={headerComponent}
        ListEmptyComponent={
          report ? (
            <EmptyStateView
              title="No entries match the current filters"
              description="Adjust category, change type, or search query to inspect all compared records."
            />
          ) : undefined
        }
        renderItem={({ item: entry }) => {
          const expanded = expandedId === entry.id;
          return (
            <Pressable
              onPress={() => setExpandedId(expanded ? null : entry.id)}
              accessibilityRole="button"
              accessibilityLabel={`Toggle details for ${entry.label}`}
              style={styles.itemGap}
            >
              <Card>
                <View style={styles.rowBetween}>
                  <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                    {entry.label}
                  </Text>
                  <StatusBadge label={entry.changeType} tone={toneForDiff(entry.changeType)} />
                </View>
                <Text
                  style={[
                    typography.caption,
                    { color: colors.textMuted, fontFamily: typography.monoFamily, marginTop: 2 },
                  ]}
                >
                  {entry.category} · {entry.recordIdentifier}
                </Text>
                <View style={styles.sideBySide}>
                  <View style={[styles.valBox, { backgroundColor: colors.codeBg }]}>
                    <Text style={[typography.label, { color: colors.textMuted }]}>OLD</Text>
                    <Text
                      style={[
                        typography.body,
                        { color: colors.textPrimary, fontFamily: typography.monoFamily },
                      ]}
                    >
                      {entry.previousValue ?? '—'}
                    </Text>
                  </View>
                  <View style={[styles.valBox, { backgroundColor: colors.codeBg }]}>
                    <Text style={[typography.label, { color: colors.textMuted }]}>NEW</Text>
                    <Text
                      style={[
                        typography.body,
                        { color: colors.textPrimary, fontFamily: typography.monoFamily },
                      ]}
                    >
                      {entry.currentValue ?? '—'}
                    </Text>
                  </View>
                </View>
                <Text
                  style={[typography.caption, { color: colors.textSecondary, marginTop: spacing.xs }]}
                >
                  Restoration: {entry.restorable ? 'Eligible (allowlisted)' : 'Not supported in MVP'}
                  {entry.warning ? ` · ${entry.warning}` : ''}
                </Text>
                {expanded ? (
                  <View
                    style={[
                      styles.valBox,
                      { backgroundColor: colors.surfaceElevated, marginTop: spacing.sm },
                    ]}
                  >
                    <Text style={[typography.label, { color: colors.textMuted }]}>
                      DETAILED RECORD
                    </Text>
                    <Text style={[typography.caption, { color: colors.textSecondary, marginTop: 4 }]}>
                      Identifier: {entry.recordIdentifier}{'\n'}
                      Classification: {entry.changeType}{'\n'}
                      {entry.reason ? `Reason: ${entry.reason}` : 'Typed normalized comparison'}
                    </Text>
                  </View>
                ) : null}
              </Card>
            </Pressable>
          );
        }}
      />
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  listContent: { padding: spacing.md, paddingBottom: spacing.xl },
  headerBlock: { gap: spacing.md, marginBottom: spacing.md },
  itemGap: { marginBottom: spacing.sm },
  chipWrap: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  chip: {
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm + 2,
    paddingVertical: spacing.xs + 2,
  },
  mtMd: { marginTop: spacing.md },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  input: {
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm + 4,
    paddingVertical: spacing.sm,
    fontSize: 14,
  },
  sideBySide: {
    flexDirection: 'row',
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  valBox: {
    flex: 1,
    borderRadius: radius.sm,
    padding: spacing.sm,
  },
});
