import React from 'react';
import { StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  ScreenContainer,
  StatusBadge,
} from '../../components/ui';
import { useAppStore } from '../../stores/useAppStore';
import { spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';

type Props = NativeStackScreenProps<RootStackParamList, 'Onboarding'>;

const SECTIONS = [
  {
    title: 'Snapshots & Version History',
    badge: 'LOCAL-FIRST',
    body: 'Stateprint captures named checkpoints of supported Android configuration, stores payloads encrypted with Android Keystore AES-256-GCM, and links each snapshot to its parent.',
  },
  {
    title: 'Deterministic Comparison',
    badge: 'TYPED DIFF',
    body: 'Compare any two snapshots to inspect exact added, removed, modified, unsupported, and uncaptured fields before making changes.',
  },
  {
    title: 'How Shizuku Works',
    badge: 'UID 2000 / 0',
    body: 'Shizuku provides an explicit privileged Binder bridge (ADB shell UID 2000 or root UID 0). Stateprint runs a narrow AIDL UserService and never treats shell as unrestricted root.',
  },
  {
    title: 'What Is Captured & Excluded',
    badge: 'PRIVACY',
    body: 'Captures allowlisted settings, current-user package metadata, and read-only AppOps. Never captures passwords, tokens, private app data, IMEI, SIM IDs, contacts, or messages.',
  },
  {
    title: 'Protected Restoration',
    badge: 'SAFETY FIRST',
    body: 'Restores only verified allowlisted settings after creating a pre-restore safety snapshot, checking concurrent changes, reading back values, and offering rollback compensation.',
  },
] as const;

export function OnboardingScreen({ navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const setOnboardingCompleted = useAppStore((s) => s.setOnboardingCompleted);

  const finish = (openConnection: boolean) => {
    setOnboardingCompleted(true);
    navigation.replace('MainTabs');
    if (openConnection) {
      navigation.navigate('Connection');
    }
  };

  return (
    <ScreenContainer>
      <View style={styles.header}>
        <Text style={[typography.titleLarge, { color: colors.textPrimary }]}>
          Welcome to Stateprint
        </Text>
        <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
          Verifiable device configuration versioning without cloud sync or arbitrary shell execution.
        </Text>
      </View>

      {SECTIONS.map((sec) => (
        <Card key={sec.title}>
          <View style={styles.cardHeader}>
            <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
              {sec.title}
            </Text>
            <StatusBadge label={sec.badge} tone="accent" />
          </View>
          <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.sm }]}>
            {sec.body}
          </Text>
        </Card>
      ))}

      <View style={styles.actions}>
        <ActionButton
          title="Set Up Shizuku Connection"
          onPress={() => finish(true)}
          accessibilityLabel="Complete onboarding and open Shizuku connection setup"
        />
        <ActionButton
          title="Continue to Dashboard"
          variant="secondary"
          onPress={() => finish(false)}
          accessibilityLabel="Complete onboarding and open dashboard"
        />
        <ActionButton
          title="Read Complete User Guide"
          variant="secondary"
          onPress={() => navigation.navigate('UserGuide')}
          accessibilityLabel="Open complete step-by-step user guide"
        />
      </View>
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  header: { marginBottom: spacing.xs },
  cardHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  actions: {
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
});
