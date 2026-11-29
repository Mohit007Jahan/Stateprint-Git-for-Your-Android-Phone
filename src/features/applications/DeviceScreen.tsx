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
  HeroCard,
  KeyValueRow,
  LoadingStateView,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
  useSafeBottomPadding,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import {
  useCapabilitiesQuery,
  useExtendedTelemetryQuery,
  useRuntimeStatusQuery,
} from '../../hooks/useStateprintQueries';
import { stateprintBridge } from '../../services/stateprintBridge';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { PackageRecord, SettingRecord } from '../../types/stateprint';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'Device'>,
  NativeStackScreenProps<RootStackParamList>
>;

export function DeviceScreen({ navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const bottomPad = useSafeBottomPadding(spacing.xl);
  const runtimeQuery = useRuntimeStatusQuery();
  const capQuery = useCapabilitiesQuery();
  const telemetryQuery = useExtendedTelemetryQuery();

  const [tab, setTab] = useState<'capabilities' | 'settings' | 'apps'>('capabilities');
  const [liveSettings, setLiveSettings] = useState<readonly SettingRecord[]>([]);
  const [settingsLoading, setSettingsLoading] = useState(false);
  const [settingsError, setSettingsError] = useState<string | null>(null);

  const [packages, setPackages] = useState<readonly PackageRecord[]>([]);
  const [nextCursor, setNextCursor] = useState<string | null>(null);
  const [appsComplete, setAppsComplete] = useState(true);
  const [appsWarning, setAppsWarning] = useState<string | undefined>(undefined);
  const [appsLoading, setAppsLoading] = useState(false);
  const [appsError, setAppsError] = useState<string | null>(null);
  const [totalObserved, setTotalObserved] = useState(0);
  const [search, setSearch] = useState('');

  const loadSettings = useCallback(async () => {
    setSettingsLoading(true);
    setSettingsError(null);
    try {
      const res = await stateprintBridge.inspectSystemSettings('ALL');
      setLiveSettings(res.settings);
    } catch (err) {
      setSettingsError(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setSettingsLoading(false);
    }
  }, []);

  const loadPackages = useCallback(async (cursor: string, reset: boolean) => {
    setAppsLoading(true);
    setAppsError(null);
    try {
      const page = await stateprintBridge.inspectPackages(cursor, 60);
      setPackages((prev) => (reset ? page.packages : [...prev, ...page.packages]));
      setNextCursor(page.nextCursor);
      setAppsComplete(page.complete);
      setAppsWarning(page.warning);
      setTotalObserved(page.totalObserved);
    } catch (err) {
      setAppsError(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setAppsLoading(false);
    }
  }, []);

  const onFocusRef = React.useRef<() => void>(() => {});
  onFocusRef.current = () => {
    runtimeQuery.refetch();
    capQuery.refetch();
    if (tab === 'settings') {
      loadSettings();
    }
  };

  useFocusEffect(
    useCallback(() => {
      onFocusRef.current();
    }, []),
  );

  useEffect(() => {
    if (tab === 'settings' && liveSettings.length === 0 && !settingsLoading && !settingsError) {
      loadSettings();
    }
    if (tab === 'apps' && packages.length === 0 && !appsLoading && !appsError) {
      loadPackages('', true);
    }
  }, [appsError, appsLoading, liveSettings.length, loadPackages, loadSettings, packages.length, settingsError, settingsLoading, tab]);

  const filteredPackages = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return packages;
    return packages.filter(
      (p) =>
        p.packageName.toLowerCase().includes(q) ||
        p.label.toLowerCase().includes(q),
    );
  }, [packages, search]);

  const segmentedHeader = (
    <View style={styles.headerBlock}>
      <HeroCard>
        <View style={styles.rowBetween}>
          <View style={styles.flex1}>
            <Text style={[typography.titleMedium, { color: colors.heroText }]}>
              {runtimeQuery.data?.deviceProfile.manufacturer ?? 'Android'}{' '}
              {runtimeQuery.data?.deviceProfile.model ?? ''}
            </Text>
            <Text
              style={[
                typography.caption,
                { color: colors.heroSubtext, fontFamily: typography.monoFamily, marginTop: 2 },
              ]}
            >
              {runtimeQuery.data?.shizuku.identity ?? 'NORMAL_APP'} (UID{' '}
              {runtimeQuery.data?.shizuku.executionUid ?? '?'})
            </Text>
          </View>
          <StatusBadge
            label={runtimeQuery.data?.shizuku.serviceReady ? 'SHIZUKU READY' : 'READ-ONLY'}
            tone={runtimeQuery.data?.shizuku.serviceReady ? 'success' : 'warning'}
          />
        </View>
      </HeroCard>

      <View
        style={[
          styles.segmentBar,
          { backgroundColor: colors.surface, borderColor: colors.border },
        ]}
      >
        {(
          [
            { id: 'capabilities', label: 'Capabilities' },
            { id: 'settings', label: 'Settings' },
            { id: 'apps', label: 'Apps' },
          ] as const
        ).map((item) => {
          const active = tab === item.id;
          return (
            <Pressable
              key={item.id}
              onPress={() => setTab(item.id)}
              accessibilityRole="tab"
              accessibilityState={{ selected: active }}
              style={[
                styles.segmentItem,
                {
                  backgroundColor: active ? colors.accent : 'transparent',
                },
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
    </View>
  );

  if (tab === 'apps') {
    return (
      <ScreenContainer scrollable={false}>
        <FlatList
          data={filteredPackages}
          keyExtractor={(item) => item.packageName}
          initialNumToRender={16}
          maxToRenderPerBatch={20}
          windowSize={7}
          contentContainerStyle={[styles.listContent, { paddingBottom: bottomPad }]}
          ListHeaderComponent={
            <View style={styles.headerBlock}>
              {segmentedHeader}
              <TextInput
                value={search}
                onChangeText={setSearch}
                placeholder={`Filter ${totalObserved > 0 ? totalObserved : ''} installed packages...`}
                placeholderTextColor={colors.textMuted}
                style={[
                  styles.input,
                  {
                    color: colors.textPrimary,
                    borderColor: colors.borderStrong,
                    backgroundColor: colors.surface,
                  },
                ]}
              />
              {!appsComplete || appsWarning ? (
                <Card style={{ borderColor: colors.warning, backgroundColor: colors.warningSubtle }}>
                  <Text style={[typography.caption, { color: colors.textPrimary }]}>
                    {appsWarning ?? `Loaded ${packages.length} of ${totalObserved} packages. Tap Load Next Page below for more.`}
                  </Text>
                </Card>
              ) : null}
            </View>
          }
          ListEmptyComponent={
            appsError ? (
              <ErrorStateView message={appsError} onRetry={() => loadPackages('', true)} />
            ) : appsLoading ? (
              <LoadingStateView message="Inspecting installed packages for current user..." />
            ) : (
              <EmptyStateView
                title="No packages loaded"
                description="Refresh the package inventory to inspect current-user applications."
                actionTitle="Load Packages"
                onAction={() => loadPackages('', true)}
              />
            )
          }
          ListFooterComponent={
            nextCursor ? (
              <ActionButton
                title={appsLoading ? 'Loading more...' : 'Load Next Page'}
                variant="secondary"
                disabled={appsLoading}
                onPress={() => loadPackages(nextCursor, false)}
                style={styles.footerBtn}
              />
            ) : undefined
          }
          renderItem={({ item: pkg }) => (
            <Pressable
              onPress={() => navigation.navigate('AppOps', { packageName: pkg.packageName })}
              accessibilityRole="button"
              accessibilityLabel={`Inspect AppOps for ${pkg.label}`}
              style={styles.itemGap}
            >
              <Card>
                <View style={styles.rowBetween}>
                  <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                    {pkg.label}
                  </Text>
                  <StatusBadge
                    label={pkg.enabled ? 'ENABLED' : 'DISABLED'}
                    tone={pkg.enabled ? 'success' : 'warning'}
                  />
                </View>
                <Text
                  style={[
                    typography.caption,
                    { color: colors.textSecondary, fontFamily: typography.monoFamily, marginTop: 2 },
                  ]}
                >
                  {pkg.packageName} · v{pkg.versionName} ({pkg.versionCode})
                </Text>
                <Text style={[typography.caption, { color: colors.textMuted, marginTop: spacing.xs }]}>
                  {pkg.isSystemApp ? 'System app' : 'User app'}
                  {pkg.protectedPackage ? ` · Protected (${pkg.protectionReason ?? 'core'})` : ''} · Tap to inspect read-only AppOps
                </Text>
                {pkg.grantedDangerousPermissions && pkg.grantedDangerousPermissions.length > 0 ? (
                  <Text
                    style={[
                      typography.caption,
                      { color: colors.info, fontFamily: typography.monoFamily, marginTop: 4 },
                    ]}
                  >
                    Granted Perms ({pkg.grantedDangerousPermissions.length}):{' '}
                    {pkg.grantedDangerousPermissions.slice(0, 5).join(', ')}
                    {pkg.grantedDangerousPermissions.length > 5
                      ? ` +${pkg.grantedDangerousPermissions.length - 5} more`
                      : ''}
                  </Text>
                ) : null}
              </Card>
            </Pressable>
          )}
        />
      </ScreenContainer>
    );
  }

  return (
    <ScreenContainer>
      {segmentedHeader}
      {tab === 'capabilities' ? (
        capQuery.isLoading ? (
          <LoadingStateView message="Probing per-operation capabilities..." />
        ) : capQuery.isError ? (
          <ErrorStateView
            message={normalizeBridgeError(capQuery.error).userFriendlyMessage}
            onRetry={() => capQuery.refetch()}
          />
        ) : !capQuery.data || capQuery.data.capabilities.length === 0 ? (
          <EmptyStateView
            title="No capabilities probed yet"
            description="Connect Shizuku or refresh to run per-operation capability probes."
            actionTitle="Refresh Capabilities"
            onAction={() => capQuery.refetch()}
          />
        ) : (
          <>
            {telemetryQuery.data ? (
              <>
                <SectionHeader title="System Build & Default Handlers" />
                <Card>
                  <KeyValueRow
                    label="Security Patch"
                    value={telemetryQuery.data.securityPatch}
                    mono
                  />
                  <KeyValueRow
                    label="Default Launcher"
                    value={telemetryQuery.data.defaultLauncher}
                    mono
                  />
                  <KeyValueRow
                    label="Default Browser"
                    value={telemetryQuery.data.defaultBrowser}
                    mono
                  />
                  <KeyValueRow
                    label="Active Keyboards (IME)"
                    value={telemetryQuery.data.enabledInputMethods}
                    mono
                  />
                  <KeyValueRow
                    label="Accessibility Services"
                    value={telemetryQuery.data.enabledAccessibilityServices}
                    mono
                  />
                </Card>
              </>
            ) : null}

            <SectionHeader
              title={`Capability Matrix (${capQuery.data.executionIdentity})`}
              rightAction={
                <ActionButton
                  title="Re-probe"
                  variant="secondary"
                  onPress={() => capQuery.refetch()}
                />
              }
            />
            {capQuery.data.capabilities.map((cap) => (
              <Card key={cap.id}>
                <View style={styles.rowBetween}>
                  <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                    {cap.name}
                  </Text>
                  <StatusBadge
                    label={
                      !cap.available
                        ? 'UNSUPPORTED'
                        : cap.writable
                          ? 'READ / WRITE'
                          : 'READ-ONLY'
                    }
                    tone={!cap.available ? 'danger' : cap.writable ? 'success' : 'info'}
                  />
                </View>
                <Text
                  style={[
                    typography.caption,
                    { color: colors.textMuted, fontFamily: typography.monoFamily, marginTop: 2 },
                  ]}
                >
                  {cap.category} · {cap.id} · Risk: {cap.riskLevel}
                </Text>
                <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
                  {cap.reason}
                </Text>
              </Card>
            ))}
          </>
        )
      ) : settingsLoading ? (
        <LoadingStateView message="Inspecting allowlisted Android system settings..." />
      ) : settingsError ? (
        <ErrorStateView message={settingsError} onRetry={loadSettings} />
      ) : liveSettings.length === 0 ? (
        <EmptyStateView
          title="No live settings inspected"
          description="Refresh to probe allowlisted Global and System settings on this device."
          actionTitle="Inspect Settings"
          onAction={loadSettings}
        />
      ) : (
        <>
          <SectionHeader
            title={`Allowlisted Settings (${liveSettings.length})`}
            rightAction={
              <ActionButton title="Refresh" variant="secondary" onPress={loadSettings} />
            }
          />
          {liveSettings.map((s) => (
            <Card key={s.id}>
              <View style={styles.rowBetween}>
                <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                  {s.label}
                </Text>
                <StatusBadge
                  label={s.captureStatus}
                  tone={s.captureStatus === 'CAPTURED' ? 'success' : 'warning'}
                />
              </View>
              <KeyValueRow label="Namespace / Key" value={`${s.namespace}/${s.key}`} mono />
              <KeyValueRow
                label="Normalized Value"
                value={s.normalizedValue ?? 'Unset / Unavailable'}
                mono
              />
              <KeyValueRow
                label="Restore Eligible"
                value={s.restorable ? 'Allowlisted (MVP)' : 'Read-only'}
              />
              {s.reason ? (
                <Text style={[typography.caption, { color: colors.textMuted, marginTop: spacing.xs }]}>
                  {s.reason}
                </Text>
              ) : null}
            </Card>
          ))}
        </>
      )}
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  listContent: { padding: spacing.md },
  headerBlock: { gap: spacing.md, marginBottom: spacing.md },
  itemGap: { marginBottom: spacing.sm },
  footerBtn: { marginTop: spacing.sm },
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
  flex1: { flex: 1 },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  input: {
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm + 2,
    fontSize: 14,
  },
});
