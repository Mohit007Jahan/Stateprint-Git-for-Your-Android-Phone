import React, { useCallback, useState } from 'react';
import { Linking, StyleSheet, Text, View } from 'react-native';
import { useFocusEffect, useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import { useQueryClient } from '@tanstack/react-query';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  ErrorStateView,
  HeroCard,
  LoadingStateView,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
  type BadgeTone,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import { queryKeys, useRuntimeStatusQuery } from '../../hooks/useStateprintQueries';
import { stateprintBridge } from '../../services/stateprintBridge';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { ShizukuConnectionState } from '../../types/stateprint';

function toneForState(state: ShizukuConnectionState): BadgeTone {
  switch (state) {
    case 'SERVICE_READY':
      return 'success';
    case 'CONNECTED_SHELL':
    case 'CONNECTED_ROOT':
    case 'SERVICE_STARTING':
      return 'info';
    case 'PERMISSION_REQUIRED':
    case 'PERMISSION_REQUESTING':
    case 'SHIZUKU_STOPPED':
    case 'SERVICE_DISCONNECTED':
      return 'warning';
    case 'SHIZUKU_NOT_INSTALLED':
    case 'PERMISSION_DENIED':
    case 'BINDER_UNAVAILABLE':
    case 'UNSUPPORTED_VERSION':
    case 'ERROR':
      return 'danger';
    default:
      return 'neutral';
  }
}

export function ConnectionScreen(): React.JSX.Element {
  const { colors } = useAppTheme();
  const navigation = useNavigation<NativeStackNavigationProp<RootStackParamList>>();
  const queryClient = useQueryClient();
  const runtimeQuery = useRuntimeStatusQuery();
  const [actionError, setActionError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const onFocusRef = React.useRef<() => void>(() => {});
  onFocusRef.current = () => {
    runtimeQuery.refetch();
  };

  useFocusEffect(
    useCallback(() => {
      onFocusRef.current();
    }, []),
  );

  const runAction = async (fn: () => Promise<unknown>) => {
    setBusy(true);
    setActionError(null);
    try {
      await fn();
      await queryClient.invalidateQueries({ queryKey: queryKeys.runtimeStatus });
      await queryClient.invalidateQueries({ queryKey: queryKeys.capabilities });
    } catch (err) {
      setActionError(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setBusy(false);
    }
  };

  if (runtimeQuery.isLoading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Inspecting Shizuku Binder and UserService state..." />
      </ScreenContainer>
    );
  }

  if (runtimeQuery.isError || !runtimeQuery.data) {
    return (
      <ScreenContainer>
        <ErrorStateView
          message={normalizeBridgeError(runtimeQuery.error).userFriendlyMessage}
          onRetry={() => runtimeQuery.refetch()}
        />
      </ScreenContainer>
    );
  }

  const shizuku = runtimeQuery.data.shizuku;
  const ready = shizuku.serviceReady;

  const tiles = [
    { label: 'Installed', value: shizuku.installed ? 'Yes' : 'No', ok: shizuku.installed },
    { label: 'Daemon', value: shizuku.running ? 'Running' : 'Stopped', ok: shizuku.running },
    { label: 'Binder', value: shizuku.binderConnected ? 'Connected' : 'Down', ok: shizuku.binderConnected },
    { label: 'Permission', value: shizuku.permissionGranted ? 'Granted' : 'Required', ok: shizuku.permissionGranted },
    { label: 'Execution UID', value: `${shizuku.identity} (${shizuku.executionUid})`, ok: shizuku.permissionGranted },
    { label: 'UserService', value: ready ? 'Ready' : 'Offline', ok: ready },
    { label: 'Server', value: shizuku.serverVersion >= 0 ? `v${shizuku.serverVersion}` : 'Unavailable', ok: shizuku.serverVersion >= 11 },
    { label: 'Sui Mode', value: shizuku.suiActive ? 'Active' : 'Standard', ok: true },
  ];

  return (
    <ScreenContainer>
      <HeroCard>
        <View style={styles.rowBetween}>
          <Text style={[typography.titleMedium, { color: colors.heroText }]}>
            Shizuku Bridge
          </Text>
          <StatusBadge label={shizuku.state} tone={toneForState(shizuku.state)} />
        </View>
        <Text style={[typography.body, { color: colors.heroSubtext, marginTop: spacing.xs }]}>
          {ready
            ? 'Privileged UserService is active. You can inspect capabilities, capture encrypted snapshots, and safely restore allowlisted settings.'
            : 'Explicit privileged bridge (UID 2000 shell or UID 0 root). Grant permission and connect UserService to enable safe restoration.'}
        </Text>

        {ready ? (
          <View style={styles.heroActions}>
            <ActionButton
              title="Capture New Snapshot"
              onPress={() => navigation.navigate('CreateSnapshot')}
              style={styles.flex1}
            />
            <ActionButton
              title="Inspect Device"
              variant="secondary"
              onPress={() => navigation.navigate('MainTabs', { screen: 'Device' })}
              style={styles.flex1}
            />
          </View>
        ) : null}
      </HeroCard>

      <SectionHeader title="Bridge Telemetry" />
      <View style={styles.tileGrid}>
        {tiles.map((t) => (
          <View
            key={t.label}
            style={[
              styles.tile,
              {
                backgroundColor: colors.surface,
                borderColor: colors.border,
              },
            ]}
          >
            <Text style={[typography.label, { color: colors.textMuted }]}>
              {t.label.toUpperCase()}
            </Text>
            <Text
              style={[
                typography.titleSmall,
                {
                  color: t.ok ? colors.textPrimary : colors.warning,
                  fontFamily: typography.monoFamily,
                  marginTop: 4,
                },
              ]}
            >
              {t.value}
            </Text>
          </View>
        ))}
      </View>

      {actionError ? <ErrorStateView message={actionError} /> : null}

      <SectionHeader title="Connection Controls" />
      <View style={styles.actions}>
        <ActionButton
          title={shizuku.permissionGranted ? 'Shizuku Permission Granted ✓' : '1. Request Shizuku Permission'}
          variant={shizuku.permissionGranted ? 'secondary' : 'primary'}
          disabled={busy}
          onPress={() => runAction(() => stateprintBridge.requestShizukuPermission())}
        />
        <ActionButton
          title={ready ? 'Reconnect Privileged UserService' : '2. Connect Privileged UserService'}
          variant={!ready && shizuku.permissionGranted ? 'primary' : 'secondary'}
          disabled={busy}
          onPress={() => runAction(() => stateprintBridge.connectPrivilegedService())}
        />
        <View style={styles.rowGap}>
          <ActionButton
            title="Disconnect"
            variant="secondary"
            disabled={busy || !ready}
            style={styles.flex1}
            onPress={() => runAction(() => stateprintBridge.disconnectPrivilegedService())}
          />
          <ActionButton
            title="Refresh State"
            variant="secondary"
            disabled={busy}
            style={styles.flex1}
            onPress={() => runAction(() => runtimeQuery.refetch())}
          />
        </View>
      </View>

      <SectionHeader title="Setup & Troubleshooting" />
      <Card>
        <Text style={[typography.titleSmall, { color: colors.textPrimary }]}>
          Common Shizuku States
        </Text>
        <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
          • Not installed: Install Shizuku from the official website or Play Store.{"\n"}
          • Stopped after reboot: Non-root Shizuku started via Wireless Debugging stops on reboot and must be started again manually in Shizuku.{"\n"}
          • Wireless Debugging unavailable: Enable Developer Options → Wireless debugging and pair Shizuku.{"\n"}
          • Binder dead / Service disconnected: Tap Refresh or reconnect the UserService after Shizuku restarts.
        </Text>
        <ActionButton
          title="Open Official Shizuku Guide"
          variant="secondary"
          style={styles.guideBtn}
          onPress={() => {
            Linking.openURL('https://shizuku.rikka.app/guide/setup/').catch(() => {});
          }}
        />
      </Card>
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
  heroActions: {
    flexDirection: 'row',
    gap: spacing.sm,
    marginTop: spacing.md,
  },
  tileGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.sm,
  },
  tile: {
    width: '48.5%',
    borderRadius: radius.md,
    borderWidth: 1,
    padding: spacing.sm + 4,
  },
  actions: { gap: spacing.sm },
  rowGap: { flexDirection: 'row', gap: spacing.sm },
  flex1: { flex: 1 },
  guideBtn: { marginTop: spacing.md },
});
