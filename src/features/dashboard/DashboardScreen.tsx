import React, { useCallback, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import { useFocusEffect, type CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { MainTabParamList, RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  BrandLogo,
  Card,
  ErrorStateView,
  HeroCard,
  KeyValueRow,
  LoadingStateView,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import {
  useExtendedTelemetryQuery,
  useInterruptedRestoresQuery,
  useRuntimeStatusQuery,
  useSnapshotsQuery,
} from '../../hooks/useStateprintQueries';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import { useJsProblems } from '../../services/diagnosticsRecorder';
import { stateprintBridge } from '../../services/stateprintBridge';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'Home'>,
  NativeStackScreenProps<RootStackParamList>
>;

export function DashboardScreen({ navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const runtimeQuery = useRuntimeStatusQuery();
  const snapshotsQuery = useSnapshotsQuery(0, 10);
  const interruptedQuery = useInterruptedRestoresQuery();
  const telemetryQuery = useExtendedTelemetryQuery();
  const [comparisonLabel, setComparisonLabel] = useState<string>(
    'Comparison unavailable (explicit check not run)',
  );
  const [checkingDiff, setCheckingDiff] = useState(false);
  const problems = useJsProblems();

  const handleRefresh = useCallback(async () => {
    await Promise.all([
      runtimeQuery.refetch(),
      snapshotsQuery.refetch(),
      interruptedQuery.refetch(),
    ]);
  }, [interruptedQuery, runtimeQuery, snapshotsQuery]);

  const onFocusRef = React.useRef<() => void>(() => {});
  onFocusRef.current = () => {
    runtimeQuery.refetch();
    snapshotsQuery.refetch();
    interruptedQuery.refetch();
  };

  useFocusEffect(
    useCallback(() => {
      onFocusRef.current();
    }, []),
  );

  const handleExplicitCompareLatest = async () => {
    const items = snapshotsQuery.data?.items ?? [];
    if (items.length < 2 || !items[0] || !items[1]) {
      setComparisonLabel('Comparison unavailable (need at least 2 snapshots)');
      return;
    }
    setCheckingDiff(true);
    try {
      const report = await stateprintBridge.compareSnapshots(items[1].id, items[0].id);
      const changed =
        report.summary.added + report.summary.removed + report.summary.modified;
      setComparisonLabel(
        report.identical
          ? 'Latest 2 snapshots match'
          : `Changes detected (${changed} field(s))`,
      );
    } catch (err) {
      setComparisonLabel(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setCheckingDiff(false);
    }
  };

  if (runtimeQuery.isLoading || snapshotsQuery.isLoading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Loading device and snapshot status..." />
      </ScreenContainer>
    );
  }

  if (runtimeQuery.isError) {
    return (
      <ScreenContainer>
        <ErrorStateView
          message={normalizeBridgeError(runtimeQuery.error).userFriendlyMessage}
          onRetry={handleRefresh}
        />
      </ScreenContainer>
    );
  }

  const runtime = runtimeQuery.data;
  const snapshots = snapshotsQuery.data;
  const latest = snapshots?.items[0] ?? null;
  const lastComplete = snapshots?.items.find((s) => s.complete) ?? null;
  const interrupted = interruptedQuery.data?.sessions ?? [];
  const osDriftDetected =
    Boolean(latest && runtime) &&
    ((typeof latest!.deviceSdkLevel === 'number' &&
      latest!.deviceSdkLevel !== runtime!.deviceProfile.sdkLevel) ||
      (typeof latest!.androidRelease === 'string' &&
        latest!.androidRelease !== runtime!.deviceProfile.androidRelease));

  const coverageTone =
    latest == null
      ? 'neutral'
      : !latest.complete
        ? 'warning'
        : 'success';
  const coverageLabel =
    latest == null
      ? 'NO SNAPSHOTS'
      : !latest.complete
        ? 'COVERAGE INCOMPLETE'
        : 'LATEST COMPLETE';

  return (
    <ScreenContainer>
      {interrupted.length > 0 && interrupted[0] ? (
        <Card style={{ borderColor: colors.danger, backgroundColor: colors.dangerSubtle }}>
          <Text style={[typography.titleSmall, { color: colors.danger }]}>
            Interrupted Restore Session Detected
          </Text>
          <Text style={[typography.body, { color: colors.textPrimary, marginTop: spacing.xs }]}>
            A previous restore operation did not finish cleanly. Inspect the recovery report before modifying settings.
          </Text>
          <ActionButton
            title="Inspect Recovery Report"
            variant="danger"
            style={styles.mtMd}
            onPress={() =>
              navigation.navigate('RestoreReport', {
                sessionId: interrupted[0]!.sessionId,
              })
            }
          />
        </Card>
      ) : null}

      {osDriftDetected ? (
        <Card style={{ borderColor: colors.info, backgroundColor: colors.infoSubtle }}>
          <Text style={[typography.titleSmall, { color: colors.info }]}>
            Android OS Build Updated Since Last Snapshot
          </Text>
          <Text style={[typography.body, { color: colors.textPrimary, marginTop: spacing.xs }]}>
            Device updated to Android {runtime?.deviceProfile.androidRelease} (Patch:{' '}
            {telemetryQuery.data?.securityPatch ?? 'current'}). Capture a post-update checkpoint to track what changed.
          </Text>
          <ActionButton
            title="Capture Post-Update Snapshot"
            style={styles.mtMd}
            onPress={() => navigation.navigate('CreateSnapshot')}
          />
        </Card>
      ) : null}

      <HeroCard>
        <View style={styles.heroHeader}>
          <BrandLogo size={46} />
          <View style={styles.flex1}>
            <Text style={[typography.titleLarge, { color: colors.heroText }]}>
              Stateprint
            </Text>
            <Text style={[typography.caption, { color: colors.heroSubtext }]}>
              {runtime?.deviceProfile.manufacturer ?? 'Android'} {runtime?.deviceProfile.model ?? ''} · API {runtime?.deviceProfile.sdkLevel ?? '?'}
            </Text>
          </View>
          <Pressable
            onPress={handleRefresh}
            accessibilityLabel="Refresh device and snapshot dashboard"
            style={[styles.refreshPill, { borderColor: colors.heroBorder }]}
          >
            <Text style={[typography.caption, { color: colors.heroText }]}>Refresh</Text>
          </Pressable>
        </View>

        <View style={styles.heroBadgeRow}>
          <StatusBadge
            label={runtime?.shizuku.state ?? 'NOT_CHECKED'}
            tone={runtime?.shizuku.serviceReady ? 'success' : 'warning'}
          />
          <StatusBadge
            label={`${snapshots?.totalCount ?? 0} SNAPSHOT(S)`}
            tone="info"
          />
        </View>

        <ActionButton
          title="Create Snapshot"
          onPress={() => navigation.navigate('CreateSnapshot')}
          style={styles.mtMd}
          accessibilityLabel="Create a new configuration snapshot"
        />
      </HeroCard>

      <SectionHeader title="Device Identity" />
      <Card>
        <KeyValueRow
          label="Manufacturer"
          value={runtime?.deviceProfile.manufacturer ?? 'Unknown'}
        />
        <KeyValueRow label="Model" value={runtime?.deviceProfile.model ?? 'Unknown'} />
        <KeyValueRow
          label="Android"
          value={`${runtime?.deviceProfile.androidRelease ?? '?'} (API ${runtime?.deviceProfile.sdkLevel ?? '?'})`}
        />
        <KeyValueRow
          label="Stateprint Version"
          value={runtime?.appVersion ?? '1.0'}
          mono
        />
      </Card>

      <SectionHeader
        title="Shizuku Bridge"
        rightAction={
          <StatusBadge
            label={runtime?.shizuku.serviceReady ? 'ACTIVE' : 'SETUP NEEDED'}
            tone={runtime?.shizuku.serviceReady ? 'success' : 'warning'}
          />
        }
      />
      <Card>
        <KeyValueRow
          label="Installed / Running"
          value={`${runtime?.shizuku.installed ? 'Installed' : 'Not detected'} · ${runtime?.shizuku.running ? 'Running' : 'Stopped'}`}
        />
        <KeyValueRow
          label="Binder / Permission"
          value={`${runtime?.shizuku.binderConnected ? 'Connected' : 'Disconnected'} · ${runtime?.shizuku.permissionGranted ? 'Granted' : 'Not granted'}`}
        />
        <KeyValueRow
          label="Execution Identity"
          value={`${runtime?.shizuku.identity ?? 'NORMAL_APP'} (UID ${runtime?.shizuku.executionUid ?? '?'})`}
          mono
        />
        <KeyValueRow
          label="UserService"
          value={runtime?.shizuku.serviceReady ? 'Ready' : 'Unavailable'}
        />
        <ActionButton
          title="Manage Shizuku Connection"
          variant="secondary"
          style={styles.mtMd}
          onPress={() => navigation.navigate('Connection')}
        />
      </Card>

      <SectionHeader
        title="Snapshot Overview"
        rightAction={<StatusBadge label={coverageLabel} tone={coverageTone} />}
      />
      <Card>
        <KeyValueRow label="Total Snapshots" value={String(snapshots?.totalCount ?? 0)} mono />
        <KeyValueRow label="Most Recent" value={latest ? latest.name : 'None'} />
        <KeyValueRow
          label="Last Successful Capture"
          value={
            lastComplete
              ? `${lastComplete.name} (${new Date(lastComplete.createdAt).toLocaleTimeString()})`
              : 'None'
          }
        />
        <KeyValueRow
          label="Incomplete Snapshots"
          value={String(snapshots?.incompleteCount ?? 0)}
          mono
        />
        <KeyValueRow label="Comparison Status" value={comparisonLabel} />
        <View style={styles.quickGrid}>
          <ActionButton
            title="Compare Latest"
            variant="secondary"
            disabled={checkingDiff || (snapshots?.totalCount ?? 0) < 2}
            onPress={handleExplicitCompareLatest}
            style={styles.gridBtn}
          />
          <ActionButton
            title="View History"
            variant="secondary"
            onPress={() => navigation.navigate('History')}
            style={styles.gridBtn}
          />
          <ActionButton
            title="Compare Configs"
            variant="secondary"
            onPress={() => navigation.navigate('Compare')}
            style={styles.gridBtn}
          />
          <ActionButton
            title="Inspect Apps"
            variant="secondary"
            onPress={() => navigation.navigate('Device')}
            style={styles.gridBtn}
          />
        </View>
        <ActionButton
          title="Inspect Live Changes vs Latest Snapshot"
          variant="secondary"
          disabled={!latest}
          style={styles.mtMd}
          onPress={() =>
            latest &&
            navigation.navigate('Compare', {
              snapshotAId: latest.id,
              snapshotBId: 'LIVE_DEVICE',
            })
          }
        />
        <ActionButton
          title={
            problems.length > 0
              ? `View Problem Log (${problems.length} Issue(s) · Share)`
              : 'Diagnostics & Problem Log'
          }
          variant={problems.length > 0 ? 'danger' : 'secondary'}
          style={styles.mtMd}
          onPress={() => navigation.navigate('Diagnostics')}
        />
        <ActionButton
          title="Complete Step-by-Step User Guide"
          variant="secondary"
          style={styles.mtMd}
          onPress={() => navigation.navigate('UserGuide')}
        />
      </Card>

      <SectionHeader title="Curated Config Presets (Safe Allowlist)" />
      <Card>
        <Text style={[typography.body, { color: colors.textSecondary }]}>
          Apply verified allowlisted settings bundles with automatic pre-restore safety snapshot, read-back verification, and compensation rollback.
        </Text>
        <View style={styles.presetCol}>
          <ActionButton
            title="Snappy UI (0.5x Animations)"
            variant="secondary"
            onPress={() => navigation.navigate('RestorePreview', { presetId: 'snappy_ui' })}
          />
          <ActionButton
            title="Balanced Stock Defaults"
            variant="secondary"
            onPress={() =>
              navigation.navigate('RestorePreview', { presetId: 'balanced_default' })
            }
          />
          <ActionButton
            title="Comfortable Reading (1.15x Font · 2m Timeout)"
            variant="secondary"
            onPress={() =>
              navigation.navigate('RestorePreview', { presetId: 'comfortable_reading' })
            }
          />
        </View>
      </Card>
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  heroHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
  },
  heroBadgeRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.md,
  },
  refreshPill: {
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm + 4,
    paddingVertical: 6,
  },
  flex1: { flex: 1 },
  mtMd: { marginTop: spacing.md },
  quickGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
    marginTop: spacing.md,
  },
  gridBtn: {
    flexGrow: 1,
    minWidth: '46%',
  },
  presetCol: {
    gap: spacing.sm,
    marginTop: spacing.md,
  },
});
