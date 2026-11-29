import React, { useEffect, useState } from 'react';
import { FlatList, StyleSheet, Text, TextInput, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  EmptyStateView,
  ErrorStateView,
  LoadingStateView,
  ScreenContainer,
  StatusBadge,
  useSafeBottomPadding,
  type BadgeTone,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import { stateprintBridge } from '../../services/stateprintBridge';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { AppOpMode, AppOpRecord } from '../../types/stateprint';

type Props = NativeStackScreenProps<RootStackParamList, 'AppOps'>;

function toneForMode(mode: AppOpMode): BadgeTone {
  switch (mode) {
    case 'ALLOWED':
      return 'success';
    case 'FOREGROUND':
      return 'info';
    case 'IGNORED':
    case 'DEFAULT':
      return 'warning';
    case 'DENIED':
      return 'danger';
    default:
      return 'neutral';
  }
}

export function AppOpsScreen({ route }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const bottomPad = useSafeBottomPadding(spacing.xl);
  const [packageName, setPackageName] = useState(
    route.params?.packageName ?? 'dev.stateprint.android',
  );
  const [records, setRecords] = useState<readonly AppOpRecord[]>([]);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const inspect = React.useCallback(async (pkg: string) => {
    const trimmed = pkg.trim();
    if (!trimmed) return;
    setLoading(true);
    setErrorMsg(null);
    try {
      const res = await stateprintBridge.inspectAppOps(trimmed);
      setRecords(res.records);
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (route.params?.packageName) {
      inspect(route.params.packageName);
    }
  }, [inspect, route.params?.packageName]);

  return (
    <ScreenContainer scrollable={false}>
      <FlatList
        data={loading || errorMsg ? [] : records}
        keyExtractor={(item) => `${item.packageName}-${item.operationId}`}
        initialNumToRender={20}
        maxToRenderPerBatch={25}
        contentContainerStyle={[styles.listContent, { paddingBottom: bottomPad }]}
        ListHeaderComponent={
          <Card style={styles.headerCard}>
            <StatusBadge label="READ-ONLY IN MVP" tone="info" />
            <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
              AppOps inspection is strictly read-only. Stateprint never modifies AppOps or runtime permissions during restoration.
            </Text>
            <View style={styles.row}>
              <TextInput
                value={packageName}
                onChangeText={setPackageName}
                placeholder="com.example.package"
                placeholderTextColor={colors.textMuted}
                autoCapitalize="none"
                style={[
                  styles.input,
                  {
                    color: colors.textPrimary,
                    borderColor: colors.borderStrong,
                    backgroundColor: colors.surfaceElevated,
                  },
                ]}
              />
              <ActionButton
                title="Inspect"
                disabled={loading || packageName.trim().length === 0}
                onPress={() => inspect(packageName)}
              />
            </View>
          </Card>
        }
        ListEmptyComponent={
          loading ? (
            <LoadingStateView message="Reading readable AppOps operations..." />
          ) : errorMsg ? (
            <ErrorStateView message={errorMsg} onRetry={() => inspect(packageName)} />
          ) : (
            <EmptyStateView
              title="No AppOps records loaded"
              description="Enter an installed package name (or tap an application on the Device tab) to inspect readable AppOps."
            />
          )
        }
        renderItem={({ item: rec }) => (
          <View style={styles.itemGap}>
            <Card>
              <View style={styles.rowBetween}>
                <Text
                  style={[
                    typography.titleSmall,
                    { color: colors.textPrimary, fontFamily: typography.monoFamily, flex: 1 },
                  ]}
                >
                  {rec.operationId}
                </Text>
                <StatusBadge label={rec.mode} tone={toneForMode(rec.mode)} />
              </View>
              <Text style={[typography.caption, { color: colors.textSecondary, marginTop: spacing.xs }]}>
                Raw: {rec.rawMode} · Source: {rec.source} · Status: {rec.captureStatus}
              </Text>
              {rec.compatibilityNote ? (
                <Text style={[typography.caption, { color: colors.textMuted, marginTop: 2 }]}>
                  {rec.compatibilityNote}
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
  listContent: { padding: spacing.md, paddingBottom: spacing.xl },
  headerCard: { marginBottom: spacing.md },
  itemGap: { marginBottom: spacing.sm },
  row: { flexDirection: 'row', gap: spacing.sm, marginTop: spacing.md, alignItems: 'center' },
  input: {
    flex: 1,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm + 4,
    paddingVertical: spacing.sm,
    fontSize: 14,
  },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
});
