import React, { useState } from 'react';
import { Alert, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useQueryClient } from '@tanstack/react-query';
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
import { queryKeys, useSnapshotDetailQuery } from '../../hooks/useStateprintQueries';
import { stateprintBridge } from '../../services/stateprintBridge';
import { useAppStore } from '../../stores/useAppStore';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';

type Props = NativeStackScreenProps<RootStackParamList, 'SnapshotDetail'>;

export function SnapshotDetailScreen({ route, navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const queryClient = useQueryClient();
  const setComparePair = useAppStore((s) => s.setComparePair);
  const { snapshotId } = route.params;
  const detailQuery = useSnapshotDetailQuery(snapshotId);

  const [renameText, setRenameText] = useState('');
  const [tagText, setTagText] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);

  if (detailQuery.isLoading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Decrypting and verifying snapshot payload..." />
      </ScreenContainer>
    );
  }

  if (detailQuery.isError || !detailQuery.data) {
    return (
      <ScreenContainer>
        <ErrorStateView
          message={normalizeBridgeError(detailQuery.error).userFriendlyMessage}
          onRetry={() => detailQuery.refetch()}
        />
      </ScreenContainer>
    );
  }

  const { snapshot, deviceProfile, settings, packages, appOps, decryptionError } =
    detailQuery.data;

  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: queryKeys.snapshotDetail(snapshotId) });
    await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
    await queryClient.invalidateQueries({ queryKey: queryKeys.activities() });
  };

  const handleRename = async () => {
    if (!renameText.trim()) return;
    setActionError(null);
    try {
      await stateprintBridge.renameSnapshot(snapshot.id, renameText.trim());
      setRenameText('');
      await refresh();
    } catch (err) {
      setActionError(normalizeBridgeError(err).userFriendlyMessage);
    }
  };

  const handleAddTag = async () => {
    if (!tagText.trim()) return;
    setActionError(null);
    try {
      await stateprintBridge.tagSnapshot(snapshot.id, tagText.trim());
      setTagText('');
      await refresh();
    } catch (err) {
      setActionError(normalizeBridgeError(err).userFriendlyMessage);
    }
  };

  const handleDelete = () => {
    Alert.alert(
      'Delete Snapshot',
      'Child snapshots will be preserved with parent status marked unavailable. Delete this snapshot?',
      [
        { text: 'Cancel', style: 'cancel' },
        {
          text: 'Delete',
          style: 'destructive',
          onPress: async () => {
            try {
              await stateprintBridge.deleteSnapshot(snapshot.id);
              await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
              navigation.goBack();
            } catch (err) {
              setActionError(normalizeBridgeError(err).userFriendlyMessage);
            }
          },
        },
      ],
    );
  };

  return (
    <ScreenContainer>
      {decryptionError ? (
        <ErrorStateView title="Decryption failed" message={decryptionError} />
      ) : null}
      {actionError ? <ErrorStateView message={actionError} /> : null}

      <Card>
        <View style={styles.rowBetween}>
          <Text style={[typography.titleMedium, { color: colors.textPrimary, flex: 1 }]}>
            {snapshot.name}
          </Text>
          <StatusBadge
            label={snapshot.complete ? 'COMPLETE' : 'INCOMPLETE'}
            tone={snapshot.complete ? 'success' : 'warning'}
          />
        </View>
        {snapshot.description ? (
          <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
            {snapshot.description}
          </Text>
        ) : null}
        <View style={styles.mtSm}>
          <KeyValueRow label="Snapshot ID" value={snapshot.id} mono />
          <KeyValueRow
            label="Created"
            value={new Date(snapshot.createdAt).toLocaleString()}
          />
          <KeyValueRow
            label="Parent"
            value={snapshot.parentSnapshotId ?? `None (${snapshot.parentStatus})`}
            mono
          />
          <KeyValueRow label="SHA-256" value={snapshot.snapshotHash.slice(0, 20) + '…'} mono />
          <KeyValueRow
            label="Device"
            value={`${deviceProfile.manufacturer} ${deviceProfile.model} (API ${deviceProfile.sdkLevel})`}
          />
          <KeyValueRow
            label="Tags"
            value={snapshot.tags.length > 0 ? snapshot.tags.join(', ') : 'None'}
          />
          {snapshot.tags.length > 0 ? (
            <View style={styles.tagRow}>
              {snapshot.tags.map((t) => (
                <Pressable
                  key={t}
                  onPress={async () => {
                    setActionError(null);
                    try {
                      await stateprintBridge.removeSnapshotTag(snapshot.id, t);
                      await refresh();
                    } catch (err) {
                      setActionError(normalizeBridgeError(err).userFriendlyMessage);
                    }
                  }}
                  accessibilityRole="button"
                  accessibilityLabel={`Remove tag ${t}`}
                  style={[
                    styles.tagChip,
                    { borderColor: colors.borderStrong, backgroundColor: colors.surfaceElevated },
                  ]}
                >
                  <Text style={[typography.caption, { color: colors.textPrimary }]}>
                    {t} ×
                  </Text>
                </Pressable>
              ))}
            </View>
          ) : null}
        </View>
      </Card>

      <View style={styles.actions}>
        <ActionButton
          title="Restore From This Snapshot"
          onPress={() => navigation.navigate('RestorePreview', { snapshotId: snapshot.id })}
        />
        <ActionButton
          title="Select for Comparison"
          variant="secondary"
          onPress={() => {
            setComparePair(snapshot.id, null);
            navigation.navigate('MainTabs', {
              screen: 'Compare',
              params: { snapshotAId: snapshot.id },
            });
          }}
        />
        <ActionButton
          title="Export Encrypted Archive"
          variant="secondary"
          onPress={() => navigation.navigate('ExportImport', { snapshotId: snapshot.id })}
        />
      </View>

      <SectionHeader title="Category Coverage" />
      <Card>
        {snapshot.categoryCoverage.map((cov) => (
          <KeyValueRow
            key={cov.category}
            label={`${cov.category} (${cov.recordCount})`}
            value={cov.captureStatus}
            mono
          />
        ))}
      </Card>

      <SectionHeader title={`Captured Settings (${settings.length})`} />
      <Card>
        {settings.length === 0 ? (
          <Text style={[typography.body, { color: colors.textSecondary }]}>
            No settings captured in this snapshot.
          </Text>
        ) : (
          settings.map((s) => (
            <KeyValueRow
              key={s.id}
              label={`${s.label} (${s.namespace.toUpperCase()})`}
              value={s.normalizedValue ?? s.captureStatus}
              mono
            />
          ))
        )}
      </Card>

      <SectionHeader title={`Packages (${packages.length}) & AppOps (${appOps.length})`} />
      <Card>
        <KeyValueRow label="Packages Captured" value={String(packages.length)} mono />
        <KeyValueRow label="AppOps Captured" value={String(appOps.length)} mono />
      </Card>

      <SectionHeader title="Manage Snapshot" />
      <Card>
        <View style={styles.inlineRow}>
          <TextInput
            value={renameText}
            onChangeText={setRenameText}
            placeholder="New snapshot name"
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
          <ActionButton title="Rename" variant="secondary" onPress={handleRename} />
        </View>
        <View style={[styles.inlineRow, styles.mtSm]}>
          <TextInput
            value={tagText}
            onChangeText={setTagText}
            placeholder="Add tag"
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
          <ActionButton title="Tag" variant="secondary" onPress={handleAddTag} />
        </View>
        <ActionButton
          title="Delete Snapshot"
          variant="danger"
          style={styles.mtMd}
          onPress={handleDelete}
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
  mtSm: { marginTop: spacing.sm },
  mtMd: { marginTop: spacing.md },
  actions: { gap: spacing.sm },
  inlineRow: { flexDirection: 'row', gap: spacing.sm, alignItems: 'center' },
  tagRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.sm,
  },
  tagChip: {
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm + 2,
    paddingVertical: spacing.xs,
  },
  input: {
    flex: 1,
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm + 4,
    paddingVertical: spacing.sm,
    fontSize: 14,
  },
});
