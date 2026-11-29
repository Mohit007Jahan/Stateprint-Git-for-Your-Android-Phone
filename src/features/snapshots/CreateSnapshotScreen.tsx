import React, { useCallback, useState } from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { useFocusEffect } from '@react-navigation/native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  ErrorStateView,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
} from '../../components/ui';
import { useCapabilitiesQuery, useRuntimeStatusQuery } from '../../hooks/useStateprintQueries';
import { useAppStore } from '../../stores/useAppStore';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type { SnapshotCategory } from '../../types/stateprint';

type Props = NativeStackScreenProps<RootStackParamList, 'CreateSnapshot'>;

const CATEGORY_OPTIONS: readonly {
  id: SnapshotCategory;
  title: string;
  description: string;
}[] = [
  {
    id: 'SYSTEM_SETTINGS',
    title: 'System Settings (Allowlisted)',
    description: 'Animation scales, screen timeout, font scale, and verified display settings.',
  },
  {
    id: 'PACKAGES',
    title: 'Installed Application Inventory',
    description: 'Package names, labels, versions, and enabled state for current user.',
  },
  {
    id: 'APP_OPS',
    title: 'AppOps (Read-Only)',
    description: 'Readable AppOps modes for selected packages.',
  },
];

export function CreateSnapshotScreen({ navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const defaultCategories = useAppStore((s) => s.defaultCategories);
  const runtimeQuery = useRuntimeStatusQuery();
  const capQuery = useCapabilitiesQuery(Boolean(runtimeQuery.data?.shizuku.serviceReady));

  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [tagsRaw, setTagsRaw] = useState('');
  const [appOpsPackagesRaw, setAppOpsPackagesRaw] = useState('dev.stateprint.android');
  const [categories, setCategories] = useState<SnapshotCategory[]>([...defaultCategories]);
  const [formError, setFormError] = useState<string | null>(null);

  const onFocusRef = React.useRef<() => void>(() => {});
  onFocusRef.current = () => {
    runtimeQuery.refetch();
    capQuery.refetch();
  };

  useFocusEffect(
    useCallback(() => {
      onFocusRef.current();
    }, []),
  );

  const toggleCategory = (cat: SnapshotCategory) => {
    setCategories((prev) =>
      prev.includes(cat) ? prev.filter((c) => c !== cat) : [...prev, cat],
    );
  };

  const handleStartCapture = () => {
    const trimmedName = name.trim();
    if (trimmedName.length === 0) {
      setFormError('Enter a snapshot name before capturing.');
      return;
    }
    if (categories.length === 0) {
      setFormError('Select at least one capture category.');
      return;
    }
    setFormError(null);
    const tags = tagsRaw
      .split(',')
      .map((t) => t.trim())
      .filter((t) => t.length > 0);
    const selectedAppOpsPackages = appOpsPackagesRaw
      .split(',')
      .map((p) => p.trim())
      .filter((p) => p.length > 0);

    navigation.replace('CaptureProgress', {
      operationId: `cap-${Date.now()}`,
      name: trimmedName,
      description: description.trim(),
      categories,
      selectedAppOpsPackages,
      tags,
    });
  };

  const shizukuReady = Boolean(runtimeQuery.data?.shizuku.serviceReady);

  return (
    <ScreenContainer>
      {!shizukuReady ? (
        <Card style={{ borderColor: colors.warning, backgroundColor: colors.warningSubtle }}>
          <Text style={[typography.titleSmall, { color: colors.warning }]}>
            Privileged UserService Not Ready
          </Text>
          <Text style={[typography.body, { color: colors.textPrimary, marginTop: spacing.xs }]}>
            Normal-app inspection may still capture readable non-privileged data, while privileged categories will be marked UNAVAILABLE or FAILED honestly.
          </Text>
          <ActionButton
            title="Check Shizuku Connection"
            variant="secondary"
            style={styles.mtSm}
            onPress={() => navigation.navigate('Connection')}
          />
        </Card>
      ) : null}

      <SectionHeader title="Snapshot Metadata" />
      <Card>
        <Text style={[typography.label, { color: colors.textMuted }]}>NAME *</Text>
        <View style={styles.presetRow}>
          {(['Clean Baseline', 'Before Config Change', 'Post-Update'] as const).map((preset) => (
            <Pressable
              key={preset}
              onPress={() => setName(preset)}
              style={[
                styles.presetChip,
                {
                  borderColor: name === preset ? colors.accent : colors.border,
                  backgroundColor: name === preset ? colors.accentSubtle : colors.surfaceElevated,
                },
              ]}
            >
              <Text
                style={[
                  typography.caption,
                  { color: name === preset ? colors.accent : colors.textSecondary },
                ]}
              >
                {preset}
              </Text>
            </Pressable>
          ))}
        </View>
        <TextInput
          value={name}
          onChangeText={setName}
          placeholder="e.g. Clean Configuration"
          placeholderTextColor={colors.textMuted}
          accessibilityLabel="Snapshot name"
          style={[
            styles.input,
            {
              color: colors.textPrimary,
              borderColor: colors.borderStrong,
              backgroundColor: colors.surfaceElevated,
            },
          ]}
        />

        <Text style={[typography.label, { color: colors.textMuted, marginTop: spacing.md }]}>
          DESCRIPTION
        </Text>
        <TextInput
          value={description}
          onChangeText={setDescription}
          placeholder="Optional notes about this checkpoint"
          placeholderTextColor={colors.textMuted}
          multiline
          accessibilityLabel="Snapshot description"
          style={[
            styles.input,
            styles.multiline,
            {
              color: colors.textPrimary,
              borderColor: colors.borderStrong,
              backgroundColor: colors.surfaceElevated,
            },
          ]}
        />

        <Text style={[typography.label, { color: colors.textMuted, marginTop: spacing.md }]}>
          TAGS (COMMA-SEPARATED)
        </Text>
        <TextInput
          value={tagsRaw}
          onChangeText={setTagsRaw}
          placeholder="baseline, pixel6"
          placeholderTextColor={colors.textMuted}
          accessibilityLabel="Snapshot tags"
          style={[
            styles.input,
            {
              color: colors.textPrimary,
              borderColor: colors.borderStrong,
              backgroundColor: colors.surfaceElevated,
            },
          ]}
        />
      </Card>

      <SectionHeader title="Capture Categories" />
      {CATEGORY_OPTIONS.map((opt) => {
        const selected = categories.includes(opt.id);
        return (
          <Pressable
            key={opt.id}
            onPress={() => toggleCategory(opt.id)}
            accessibilityRole="checkbox"
            accessibilityState={{ checked: selected }}
          >
            <Card
              style={{
                borderColor: selected ? colors.accent : colors.border,
                backgroundColor: selected ? colors.accentSubtle : colors.surface,
              }}
            >
              <View style={styles.rowBetween}>
                <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                  {opt.title}
                </Text>
                <StatusBadge
                  label={selected ? 'SELECTED' : 'SKIPPED'}
                  tone={selected ? 'accent' : 'neutral'}
                />
              </View>
              <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
                {opt.description}
              </Text>
            </Card>
          </Pressable>
        );
      })}

      {categories.includes('APP_OPS') ? (
        <Card>
          <Text style={[typography.label, { color: colors.textMuted }]}>
            APPOPS TARGET PACKAGES (COMMA-SEPARATED)
          </Text>
          <TextInput
            value={appOpsPackagesRaw}
            onChangeText={setAppOpsPackagesRaw}
            placeholder="com.example.app"
            placeholderTextColor={colors.textMuted}
            autoCapitalize="none"
            accessibilityLabel="AppOps target package names"
            style={[
              styles.input,
              {
                color: colors.textPrimary,
                borderColor: colors.borderStrong,
                backgroundColor: colors.surfaceElevated,
              },
            ]}
          />
        </Card>
      ) : null}

      {capQuery.data ? (
        <Card>
          <Text style={[typography.caption, { color: colors.textSecondary }]}>
            Verified available capabilities on {capQuery.data.executionIdentity}:{' '}
            {capQuery.data.capabilities.filter((c) => c.available).length} /{' '}
            {capQuery.data.capabilities.length}
          </Text>
        </Card>
      ) : null}

      {formError ? <ErrorStateView title="Validation error" message={formError} /> : null}

      <ActionButton
        title="Capture Encrypted Snapshot"
        onPress={handleStartCapture}
        accessibilityLabel="Start capturing encrypted snapshot"
      />
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  input: {
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm + 4,
    paddingVertical: spacing.sm + 2,
    marginTop: spacing.xs,
    fontSize: 14,
  },
  multiline: { minHeight: 72, textAlignVertical: 'top' },
  rowBetween: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  mtSm: { marginTop: spacing.sm },
  presetRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: spacing.xs,
    marginTop: spacing.xs,
    marginBottom: spacing.xs,
  },
  presetChip: {
    borderWidth: 1,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm + 2,
    paddingVertical: 5,
  },
});
