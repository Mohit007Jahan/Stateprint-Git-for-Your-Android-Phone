import React, { useState } from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useQueryClient } from '@tanstack/react-query';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  ErrorStateView,
  KeyValueRow,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import { queryKeys, useSnapshotsQuery } from '../../hooks/useStateprintQueries';
import { stateprintBridge } from '../../services/stateprintBridge';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { ImportValidationResult } from '../../types/stateprint';

type Props = NativeStackScreenProps<RootStackParamList, 'ExportImport'>;

export function ExportImportScreen({ route, navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const queryClient = useQueryClient();
  const snapshotsQuery = useSnapshotsQuery(0, 20);

  const [selectedSnapshotId, setSelectedSnapshotId] = useState(
    route.params?.snapshotId ?? '',
  );
  const [exportPassword, setExportPassword] = useState('');
  const [exportStatus, setExportStatus] = useState<string | null>(null);

  const [importUri, setImportUri] = useState('');
  const [importValidation, setImportValidation] =
    useState<ImportValidationResult | null>(null);
  const [importPassword, setImportPassword] = useState('');
  const [importStatus, setImportStatus] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const effectiveSnapshotId =
    selectedSnapshotId || snapshotsQuery.data?.items[0]?.id || '';

  const handleExport = async () => {
    if (!effectiveSnapshotId) {
      setErrorMsg('Create or select a snapshot before exporting.');
      return;
    }
    if (exportPassword.length < 8) {
      setErrorMsg('Enter an export password of at least 8 characters.');
      return;
    }
    setBusy(true);
    setErrorMsg(null);
    setExportStatus(null);
    try {
      const destUri = await stateprintBridge.pickExportDestination(
        `stateprint-${effectiveSnapshotId.slice(0, 8)}.spexport`,
      );
      const res = await stateprintBridge.exportSnapshot(
        effectiveSnapshotId,
        destUri,
        exportPassword,
      );
      setExportPassword('');
      setExportStatus(`Exported ${res.fileName} (${res.exportedBytes} bytes).`);
      await queryClient.invalidateQueries({ queryKey: queryKeys.activities() });
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setBusy(false);
    }
  };

  const handlePickAndValidateImport = async () => {
    setBusy(true);
    setErrorMsg(null);
    setImportStatus(null);
    try {
      const uri = await stateprintBridge.pickImportArchive();
      setImportUri(uri);
      const validation = await stateprintBridge.validateImport(uri);
      setImportValidation(validation);
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setBusy(false);
    }
  };

  const handleImport = async () => {
    if (!importUri) return;
    if (importPassword.length === 0) {
      setErrorMsg('Enter the archive decryption password.');
      return;
    }
    setBusy(true);
    setErrorMsg(null);
    try {
      const imported = await stateprintBridge.importSnapshot(
        importUri,
        importPassword,
      );
      setImportPassword('');
      setImportStatus(
        `Imported "${imported.name}" without modifying device settings.`,
      );
      await queryClient.invalidateQueries({ queryKey: queryKeys.snapshots() });
      await queryClient.invalidateQueries({ queryKey: queryKeys.activities() });
      navigation.navigate('SnapshotDetail', { snapshotId: imported.id });
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setBusy(false);
    }
  };

  return (
    <ScreenContainer>
      {errorMsg ? <ErrorStateView message={errorMsg} /> : null}

      <SectionHeader title="Encrypted Export" />
      <Card>
        <Text style={[typography.body, { color: colors.textSecondary }]}>
          Exports are encrypted with PBKDF2-HMAC-SHA256 + AES-256-GCM. Passwords are never stored.
        </Text>
        <KeyValueRow
          label="Target Snapshot"
          value={effectiveSnapshotId || 'None available'}
          mono
        />
        {(snapshotsQuery.data?.items.length ?? 0) > 0 ? (
          <View style={styles.chipWrap}>
            {snapshotsQuery.data?.items.map((snap) => {
              const selected = snap.id === effectiveSnapshotId;
              return (
                <Pressable
                  key={snap.id}
                  onPress={() => setSelectedSnapshotId(snap.id)}
                  style={[
                    styles.chip,
                    {
                      borderColor: selected ? colors.accent : colors.border,
                      backgroundColor: selected
                        ? colors.accentSubtle
                        : colors.surfaceElevated,
                    },
                  ]}
                >
                  <Text
                    style={[
                      typography.caption,
                      { color: selected ? colors.accent : colors.textPrimary },
                    ]}
                  >
                    {snap.name}
                  </Text>
                </Pressable>
              );
            })}
          </View>
        ) : null}
        <TextInput
          value={exportPassword}
          onChangeText={setExportPassword}
          placeholder="Export password (min 8 chars)"
          placeholderTextColor={colors.textMuted}
          secureTextEntry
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
          title="Choose File & Export Encrypted Snapshot"
          disabled={busy || !effectiveSnapshotId}
          onPress={handleExport}
          style={styles.mtMd}
        />
        {exportStatus ? (
          <Text style={[typography.body, { color: colors.success, marginTop: spacing.sm }]}>
            {exportStatus}
          </Text>
        ) : null}
      </Card>

      <SectionHeader title="Encrypted Import" />
      <Card>
        <Text style={[typography.body, { color: colors.textSecondary }]}>
          Importing validates archive structure, schema, and integrity. Device settings are never changed automatically.
        </Text>
        <ActionButton
          title="Select & Validate Archive"
          variant="secondary"
          disabled={busy}
          onPress={handlePickAndValidateImport}
          style={styles.mtMd}
        />

        {importValidation ? (
          <View style={styles.mtMd}>
            <StatusBadge
              label={importValidation.valid ? 'ARCHIVE VALID' : 'ARCHIVE REJECTED'}
              tone={importValidation.valid ? 'success' : 'danger'}
            />
            <KeyValueRow
              label="Snapshot Name"
              value={importValidation.snapshotName ?? 'Unknown'}
            />
            <KeyValueRow
              label="Source Device"
              value={importValidation.sourceDeviceLabel ?? 'Unknown'}
            />
            <KeyValueRow
              label="Format Version"
              value={String(importValidation.archiveFormatVersion)}
              mono
            />
            {importValidation.warnings.map((w, i) => (
              <Text
                key={i}
                style={[typography.caption, { color: colors.warning, marginTop: spacing.xs }]}
              >
                • {w}
              </Text>
            ))}
            {importValidation.valid ? (
              <>
                <TextInput
                  value={importPassword}
                  onChangeText={setImportPassword}
                  placeholder="Enter archive password"
                  placeholderTextColor={colors.textMuted}
                  secureTextEntry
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
                  title="Decrypt & Import Snapshot"
                  disabled={busy}
                  onPress={handleImport}
                  style={styles.mtMd}
                />
              </>
            ) : null}
          </View>
        ) : null}

        {importStatus ? (
          <Text style={[typography.body, { color: colors.success, marginTop: spacing.sm }]}>
            {importStatus}
          </Text>
        ) : null}
      </Card>
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  input: {
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm + 4,
    paddingVertical: spacing.sm + 2,
    marginTop: spacing.md,
    fontSize: 14,
  },
  mtMd: { marginTop: spacing.md },
  chipWrap: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.sm,
  },
  chip: {
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm + 2,
    paddingVertical: spacing.xs + 2,
  },
});
