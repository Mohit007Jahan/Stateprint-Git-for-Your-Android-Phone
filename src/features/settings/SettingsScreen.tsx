import React, { useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, View } from 'react-native';
import type { CompositeScreenProps } from '@react-navigation/native';
import type { BottomTabScreenProps } from '@react-navigation/bottom-tabs';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useQueryClient } from '@tanstack/react-query';
import type { MainTabParamList, RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  KeyValueRow,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
} from '../../components/ui';
import { queryKeys } from '../../hooks/useStateprintQueries';
import { useJsProblems } from '../../services/diagnosticsRecorder';
import { stateprintBridge } from '../../services/stateprintBridge';
import { useAppStore } from '../../stores/useAppStore';
import { radius, spacing, typography, type ThemeMode } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { SnapshotCategory } from '../../types/stateprint';

type Props = CompositeScreenProps<
  BottomTabScreenProps<MainTabParamList, 'Settings'>,
  NativeStackScreenProps<RootStackParamList>
>;

export function SettingsScreen({ navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const queryClient = useQueryClient();
  const {
    themeMode,
    setThemeMode,
    biometricLockEnabled,
    setBiometricLockEnabled,
    defaultCategories,
    toggleDefaultCategory,
  } = useAppStore();
  const problems = useJsProblems();
  const [maintenanceStatus, setMaintenanceStatus] = useState<string | null>(null);

  const handleToggleBiometric = async () => {
    try {
      const ok = await stateprintBridge.authenticateBiometric(
        biometricLockEnabled
          ? 'Verify identity to disable Stateprint app lock'
          : 'Verify identity to enable Stateprint app lock',
      );
      if (ok) {
        setBiometricLockEnabled(!biometricLockEnabled);
      }
    } catch (err) {
      setMaintenanceStatus(
        err instanceof Error ? err.message : 'Biometric authentication failed.',
      );
    }
  };

  const handlePruneSafety = async () => {
    try {
      const res = await stateprintBridge.pruneSafetySnapshots(3);
      setMaintenanceStatus(
        res.prunedCount > 0
          ? `Pruned ${res.prunedCount} older pre-restore safety snapshot(s).`
          : 'No excess safety snapshots found (kept newest 3).',
      );
      await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
    } catch (err) {
      setMaintenanceStatus(
        err instanceof Error ? err.message : 'Unable to prune safety snapshots.',
      );
    }
  };

  const handleClearData = () => {
    Alert.alert(
      'Clear All Local Data',
      'This permanently deletes all encrypted snapshots, restore history, and audit records from this device.',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Delete All',
          style: 'destructive',
          onPress: async () => {
            await stateprintBridge.clearAllLocalData();
            await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
            await queryClient.invalidateQueries({ queryKey: queryKeys.activities() });
          },
        },
      ],
    );
  };

  return (
    <ScreenContainer>
      <SectionHeader title="Appearance" />
      <Card>
        <View style={styles.row}>
          {(['system', 'light', 'dark'] as readonly ThemeMode[]).map((mode) => (
            <Pressable
              key={mode}
              onPress={() => setThemeMode(mode)}
              style={[
                styles.chip,
                {
                  borderColor: themeMode === mode ? colors.accent : colors.border,
                  backgroundColor:
                    themeMode === mode ? colors.accentSubtle : colors.surfaceElevated,
                },
              ]}
            >
              <Text
                style={[
                  typography.caption,
                  { color: themeMode === mode ? colors.accent : colors.textPrimary },
                ]}
              >
                {mode.toUpperCase()}
              </Text>
            </Pressable>
          ))}
        </View>
      </Card>

      <SectionHeader title="Snapshot Defaults" />
      <Card>
        {(['SYSTEM_SETTINGS', 'PACKAGES', 'APP_OPS'] as readonly SnapshotCategory[]).map(
          (cat) => {
            const active = defaultCategories.includes(cat);
            return (
              <Pressable
                key={cat}
                onPress={() => toggleDefaultCategory(cat)}
                style={styles.kvRow}
              >
                <Text style={[typography.body, { color: colors.textPrimary }]}>{cat}</Text>
                <StatusBadge
                  label={active ? 'ENABLED' : 'OFF'}
                  tone={active ? 'accent' : 'neutral'}
                />
              </Pressable>
            );
          },
        )}
      </Card>

      <SectionHeader title="Security, Privacy & Transfer" />
      <Card>
        <KeyValueRow label="Local Encryption" value="Android Keystore AES-256-GCM" />
        <KeyValueRow label="Cloud Backup" value="Disabled (allowBackup=false)" />
        <Pressable onPress={handleToggleBiometric} style={styles.kvRow}>
          <Text style={[typography.body, { color: colors.textPrimary }]}>
            Biometric / Screen Lock Gate
          </Text>
          <StatusBadge
            label={biometricLockEnabled ? 'ENABLED' : 'OFF'}
            tone={biometricLockEnabled ? 'success' : 'neutral'}
          />
        </Pressable>
        {maintenanceStatus ? (
          <Text style={[typography.caption, { color: colors.accent, marginTop: spacing.xs }]}>
            {maintenanceStatus}
          </Text>
        ) : null}
        <View style={styles.actions}>
          <ActionButton
            title="Privacy & Data Policy"
            variant="secondary"
            onPress={() => navigation.navigate('Privacy')}
          />
          <ActionButton
            title="Export / Import Encrypted Snapshots"
            variant="secondary"
            onPress={() => navigation.navigate('ExportImport')}
          />
        </View>
      </Card>

      <SectionHeader title="Shizuku & Diagnostics" />
      <Card>
        <View style={styles.actions}>
          <ActionButton
            title="Shizuku Connection"
            variant="secondary"
            onPress={() => navigation.navigate('Connection')}
          />
          <ActionButton
            title={
              problems.length > 0
                ? `Problem Log & Bug Report (${problems.length} Issue(s))`
                : 'Diagnostics & Problem Log (Share Report)'
            }
            variant={problems.length > 0 ? 'primary' : 'secondary'}
            onPress={() => navigation.navigate('Diagnostics')}
          />
          <ActionButton
            title="Complete App User Guide"
            variant="secondary"
            onPress={() => navigation.navigate('UserGuide')}
          />
          <ActionButton
            title="Prune Older Safety Snapshots (Keep 3)"
            variant="secondary"
            onPress={handlePruneSafety}
          />
          <ActionButton
            title="About & Open-Source Licenses"
            variant="secondary"
            onPress={() => navigation.navigate('AboutLicenses')}
          />
          <ActionButton
            title="Review Onboarding"
            variant="secondary"
            onPress={() => navigation.navigate('Onboarding')}
          />
        </View>
      </Card>

      <SectionHeader title="Data Management" />
      <Card>
        <ActionButton
          title="Delete All Local Snapshots & History"
          variant="danger"
          onPress={handleClearData}
        />
      </Card>
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', gap: spacing.sm },
  chip: {
    flex: 1,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingVertical: spacing.sm,
    alignItems: 'center',
  },
  kvRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingVertical: spacing.sm,
  },
  actions: { gap: spacing.sm, marginTop: spacing.sm },
});
