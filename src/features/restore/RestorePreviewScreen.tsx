import React, { useEffect, useState } from 'react';
import { Pressable, StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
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
import type { RestorePlan } from '../../types/stateprint';

type Props = NativeStackScreenProps<RootStackParamList, 'RestorePreview'>;

export function RestorePreviewScreen({ route, navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const { snapshotId, presetId, preselectedSettingIds } = route.params;
  const [plan, setPlan] = useState<RestorePlan | null>(null);
  const [selectedSettingIds, setSelectedSettingIds] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [confirming, setConfirming] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const loadPlan = React.useCallback(async () => {
    setLoading(true);
    setErrorMsg(null);
    try {
      const res = presetId
        ? await stateprintBridge.buildPresetRestorePlan(presetId)
        : await stateprintBridge.buildRestorePlan(
            snapshotId ?? '',
            preselectedSettingIds ?? [],
          );
      setPlan(res);
      setSelectedSettingIds(
        res.entries
          .filter(
            (e) =>
              e.eligible &&
              (preselectedSettingIds && preselectedSettingIds.length > 0
                ? preselectedSettingIds.includes(e.settingId)
                : e.selectedByDefault),
          )
          .map((e) => e.settingId),
      );
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setLoading(false);
    }
  }, [preselectedSettingIds, presetId, snapshotId]);

  useEffect(() => {
    loadPlan();
  }, [loadPlan]);

  const toggleEntry = (settingId: string) => {
    setSelectedSettingIds((prev) =>
      prev.includes(settingId)
        ? prev.filter((id) => id !== settingId)
        : [...prev, settingId],
    );
  };

  if (loading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Building verified restore plan and checking current device values..." />
      </ScreenContainer>
    );
  }

  if (errorMsg || !plan) {
    return (
      <ScreenContainer>
        <ErrorStateView
          message={errorMsg ?? 'Restore plan unavailable'}
          onRetry={loadPlan}
        />
      </ScreenContainer>
    );
  }

  const eligibleSelectedCount = plan.entries.filter(
    (e) => e.eligible && selectedSettingIds.includes(e.settingId),
  ).length;

  return (
    <ScreenContainer>
      <Card>
        <View style={styles.rowBetween}>
          <Text style={[typography.titleMedium, { color: colors.textPrimary, flex: 1 }]}>
            Restore Preview: {plan.targetSnapshotName}
          </Text>
          <StatusBadge
            label={plan.compatibleDevice ? 'COMPATIBLE' : 'MISMATCH'}
            tone={plan.compatibleDevice ? 'success' : 'warning'}
          />
        </View>
        <KeyValueRow label="Compatibility" value={plan.compatibilityMessage} />
        <KeyValueRow
          label="Pre-Restore Safety Snapshot"
          value={plan.safetySnapshotRequired ? 'Mandatory before write' : 'Not required'}
        />
      </Card>

      <SectionHeader title={`Planned Settings (${plan.entries.length})`} />
      {plan.entries.map((entry) => {
        const checked = selectedSettingIds.includes(entry.settingId);
        return (
          <Pressable
            key={entry.settingId}
            disabled={!entry.eligible}
            onPress={() => toggleEntry(entry.settingId)}
            accessibilityRole="checkbox"
            accessibilityState={{ checked: entry.eligible && checked, disabled: !entry.eligible }}
          >
            <Card
              style={{
                borderColor: !entry.eligible
                  ? colors.border
                  : checked
                    ? colors.accent
                    : colors.borderStrong,
                opacity: entry.eligible ? 1 : 0.72,
              }}
            >
              <View style={styles.rowBetween}>
                <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                  {entry.label}
                </Text>
                <StatusBadge
                  label={
                    !entry.eligible
                      ? 'SKIPPED'
                      : checked
                        ? 'WILL APPLY'
                        : 'DESELECTED'
                  }
                  tone={!entry.eligible ? 'neutral' : checked ? 'accent' : 'warning'}
                />
              </View>
              <KeyValueRow label="Current Value" value={entry.currentValue ?? '—'} mono />
              <KeyValueRow label="Target Value" value={entry.targetValue ?? '—'} mono />
              <Text style={[typography.caption, { color: colors.textSecondary, marginTop: spacing.xs }]}>
                {entry.reason}
              </Text>
              {entry.conflictDetected ? (
                <Text style={[typography.caption, { color: colors.danger, marginTop: spacing.xs }]}>
                  Conflict detected: device state changed unexpectedly.
                </Text>
              ) : null}
            </Card>
          </Pressable>
        );
      })}

      <ActionButton
        title={
          confirming
            ? 'Preparing Execution...'
            : `Confirm & Execute Safe Restore (${eligibleSelectedCount})`
        }
        disabled={confirming || eligibleSelectedCount === 0}
        onPress={async () => {
          setConfirming(true);
          try {
            const confirmedPlan = presetId
              ? await stateprintBridge.buildPresetRestorePlan(presetId)
              : await stateprintBridge.buildRestorePlan(
                  snapshotId ?? '',
                  selectedSettingIds,
                );
            navigation.replace('RestoreExecution', {
              planId: confirmedPlan.planId,
              confirmationToken: confirmedPlan.confirmationToken,
              targetSnapshotName: confirmedPlan.targetSnapshotName,
            });
          } catch (err) {
            setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
            setConfirming(false);
          }
        }}
      />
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
