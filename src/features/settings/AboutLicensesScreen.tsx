import React from 'react';
import { Text } from 'react-native';
import { Card, KeyValueRow, ScreenContainer, SectionHeader } from '../../components/ui';
import { spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';

const LICENSES = [
  'React & React Native (MIT License)',
  'React Navigation (MIT License)',
  'TanStack Query (MIT License)',
  'Zustand (MIT License)',
  'Shizuku API & Provider — RikkaApps (Apache License 2.0)',
  'AndroidX Room & Lifecycle (Apache License 2.0)',
  'Kotlin Standard Library & Coroutines (Apache License 2.0)',
] as const;

export function AboutLicensesScreen(): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <ScreenContainer>
      <Card>
        <Text style={[typography.titleMedium, { color: colors.textPrimary }]}>
          Stateprint
        </Text>
        <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
          Git for Your Android Phone — local-first, offline-first device configuration versioning.
        </Text>
        <KeyValueRow label="Application ID" value="dev.stateprint.android" mono />
        <KeyValueRow label="Primary Principle" value="Verify before claiming" />
      </Card>

      <SectionHeader title="Open-Source Licenses" />
      <Card>
        {LICENSES.map((lic) => (
          <Text
            key={lic}
            style={[typography.body, { color: colors.textSecondary, marginBottom: spacing.xs }]}
          >
            • {lic}
          </Text>
        ))}
      </Card>
    </ScreenContainer>
  );
}
