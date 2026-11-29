import React from 'react';
import { Text } from 'react-native';
import { Card, ScreenContainer, SectionHeader } from '../../components/ui';
import { spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';

const PRIVACY_ITEMS = [
  {
    title: 'What Stateprint Collects',
    body: 'Allowlisted Android system settings (animation scales, screen timeout, font scale), current-user installed package metadata (package name, label, version, enabled state), non-identifying device model/OS release, and user-selected read-only AppOps modes.',
  },
  {
    title: 'What Is Strictly Excluded',
    body: 'Passwords, auth tokens, private app data directories, app databases, messages, contacts, call logs, IMEI, SIM identifiers, hardware serials, account credentials, and location history are never collected.',
  },
  {
    title: 'Where Data Is Stored & Encrypted',
    body: 'All snapshot payloads are serialized deterministically, hashed with SHA-256, and encrypted with AES-256-GCM using a unique random 96-bit IV per write and a key stored in Android Keystore. Android Auto Backup is disabled.',
  },
  {
    title: 'Offline Guarantee & Exports',
    body: 'No network backend, analytics SDK, or cloud sync exists. Manual exports require a user-chosen password (PBKDF2-HMAC-SHA256 + AES-256-GCM) that is never persisted.',
  },
  {
    title: 'How Data Is Deleted',
    body: 'Deleting an individual snapshot removes its encrypted payload while preserving child snapshot integrity. Clearing local data in Settings removes all snapshots, restore audit sessions, and activity logs.',
  },
] as const;

export function PrivacyScreen(): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <ScreenContainer>
      <SectionHeader title="Privacy & Encryption Architecture" />
      {PRIVACY_ITEMS.map((item) => (
        <Card key={item.title}>
          <Text style={[typography.titleSmall, { color: colors.textPrimary }]}>
            {item.title}
          </Text>
          <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
            {item.body}
          </Text>
        </Card>
      ))}
    </ScreenContainer>
  );
}
