import React, { useMemo, useState } from 'react';
import { Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { useNavigation } from '@react-navigation/native';
import type { NativeStackNavigationProp } from '@react-navigation/native-stack';
import type { RootStackParamList } from '../../app/navigation/types';
import {
  ActionButton,
  Card,
  HeroCard,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
} from '../../components/ui';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';

interface GuideSection {
  readonly id: string;
  readonly step: string;
  readonly title: string;
  readonly badge: string;
  readonly summary: string;
  readonly instructions: readonly string[];
  readonly actionLabel?: string;
  readonly actionRoute?: 'Connection' | 'CreateSnapshot' | 'Diagnostics' | 'ExportImport';
}

const GUIDE_SECTIONS: readonly GuideSection[] = [
  {
    id: 'step-1',
    step: '01',
    title: 'First Launch, Preferences & Offline Privacy',
    badge: 'START HERE',
    summary:
      'Stateprint runs 100% locally on your Android device with zero cloud sync, analytics, or background telemetry.',
    instructions: [
      'On first launch, review the Privacy & Safety overview on the Onboarding screen.',
      'Your UI theme (System / Light / Dark), default snapshot categories, and optional Biometric Lock preference are stored locally in private SharedPreferences (never backed up to Google Drive because android:allowBackup="false").',
      'Even without Shizuku connected, Stateprint lets you read allowlisted non-restricted settings, inspect installed current-user packages, and manage existing encrypted snapshots.',
    ],
  },
  {
    id: 'step-2',
    step: '02',
    title: 'Installing, Starting & Connecting Shizuku',
    badge: 'UID 2000 / 0',
    summary:
      'Shizuku gives Stateprint an explicit privileged Binder bridge (ADB Shell UID 2000 or Root UID 0) without running unrestricted root shells.',
    instructions: [
      'Install the official Shizuku app on your Android phone (Play Store or GitHub releases).',
      'Without root: Enable Developer Options → Wireless Debugging → open Shizuku → Pair & Start via Wireless Debugging. With root/Sui: start Shizuku directly via root.',
      'Open Stateprint → Home → Manage Shizuku Connection (or Settings → Shizuku Connection).',
      'Tap "1. Request Shizuku Permission" and choose "Allow all the time" in the Shizuku prompt.',
      'Tap "2. Connect Privileged UserService". Once UserService Ready shows Yes (Execution UID 2000 SHELL or 0 ROOT), future app opens automatically reconnect silently.',
      'Important: Non-root Shizuku started via Wireless Debugging stops when your phone reboots. After a reboot, start Shizuku again and reopen Stateprint.',
    ],
    actionLabel: 'Open Shizuku Connection',
    actionRoute: 'Connection',
  },
  {
    id: 'step-3',
    step: '03',
    title: 'Inspecting Capabilities, Live Settings, Apps & Roles',
    badge: 'DEVICE TAB',
    summary:
      'Always verify what your device and current privilege level actually support before modifying anything.',
    instructions: [
      'Open the bottom "Device" tab.',
      'Capabilities tab: Shows System Build Security Patch, Default Launcher, Default Browser, Active Keyboards (IME), Accessibility Services, and the live Capability Matrix tested per operation.',
      'Settings tab: Reads real-time normalized values from Android (window/transition/animator scales, screen timeout, font scale, brightness, refresh rate, Night Light, Private DNS, auto-rotate, haptics).',
      'Apps tab: Lists paginated current-user applications (including disabled apps), version codes, Protected Package status, and granted sensitive runtime permissions (CAMERA, LOCATION, MICROPHONE, CONTACTS, etc.). Tap any app to inspect its read-only AppOps.',
    ],
  },
  {
    id: 'step-4',
    step: '04',
    title: 'Capturing Your First Encrypted Snapshot',
    badge: 'COMMIT',
    summary:
      'Think of a Snapshot like a Git commit: it records normalized state, computes a SHA-256 hash, and encrypts the payload inside Android Keystore.',
    instructions: [
      'Tap "Create Snapshot" on the Home screen.',
      'Choose a quick preset name (e.g., "Clean Baseline") or enter a custom name, optional description, and comma-separated tags (e.g., baseline, pixel6).',
      'Select Categories: SYSTEM_SETTINGS, PACKAGES, and optionally APP_OPS (enter comma-separated target packages like dev.stateprint.android or leave default).',
      'Tap "Capture Encrypted Snapshot". Live progress cards show each step while Stateprint canonicalizes JSON, computes SHA-256 integrity hashes, and encrypts with AES-256-GCM (hardware Keystore IV) into Room SQLite.',
      'Each new snapshot automatically links its parentSnapshotId to the previous snapshot to build an unbroken commit history.',
    ],
    actionLabel: 'Create a Snapshot Now',
    actionRoute: 'CreateSnapshot',
  },
  {
    id: 'step-5',
    step: '05',
    title: 'Inspecting Details, Commit Graph & Maintenance',
    badge: 'HISTORY TAB',
    summary:
      'Trace every device change over time or audit every snapshot, restore, and export action.',
    instructions: [
      'Open the bottom "History" tab → "Commit Tree" to see snapshots ordered newest-first along a vertical Git rail showing parent pointers (↳) and Safety Checkpoints.',
      'Tap any snapshot to view SHA-256 hash, category coverage, device profile, captured settings, packages/permissions count, add or remove tags, or rename/delete snapshots.',
      'Deleting a parent snapshot safely removes its encrypted payload while preserving child snapshots (marking their parentStatus as PARENT_UNAVAILABLE).',
      'Switch to "Audit Log" for the chronological activity ledger, or tap "Prune Older Safety Snapshots" in History/Settings to keep only the 3 newest pre-restore safety checkpoints.',
    ],
  },
  {
    id: 'step-6',
    step: '06',
    title: 'Comparing Two Snapshots or Live Phone ("git status")',
    badge: 'COMPARE TAB',
    summary:
      'Detect exact settings drift, app installs/updates, or newly granted sensitive permissions cleanly.',
    instructions: [
      'Open the bottom "Compare" tab (or tap "Compare Live" on any commit in History / Home).',
      'Under Snapshot A, choose your older baseline commit.',
      'Under Target B, pick either "Live Phone (git status)" to compare your baseline directly against your current phone right now, OR pick a newer stored Snapshot B.',
      'Tap "Compare Snapshots". Filter results by Category (Settings / Packages / AppOps), Change Type (CHANGES_ONLY, MODIFIED, ADDED, REMOVED, UNSUPPORTED), or text search.',
      'Tap any diff row to expand full identifier & classification details. Tap "Share Markdown Diff" to export a clean Markdown changelog table.',
      'If allowlisted system settings differ, tap "Revert X to A" directly to cherry-pick them back to your baseline!',
    ],
  },
  {
    id: 'step-7',
    step: '07',
    title: 'Safe Allowlisted Restores, Presets & Compensation Rollback',
    badge: 'RESTORE ENGINE',
    summary:
      'Stateprint strictly allows restoration only for 5 verified settings so your phone is never bricked by unsafe writes.',
    instructions: [
      'Verified MVP Restore Allowlist: Window animation scale (0.0–10.0), Transition animation scale (0.0–10.0), Animator duration scale (0.0–10.0), Screen timeout (5000–1800000 ms), and Font scale (0.5–2.0).',
      'AppOps remain strictly read-only, and disabling/uninstalling packages is intentionally blocked.',
      'You can restore either from Snapshot Detail → "Restore From This Snapshot", Compare → "Revert to A", or Home → Curated Config Presets ("Snappy UI 0.5x", "Balanced Stock Defaults", "Comfortable Reading").',
      'On Restore Preview: inspect current vs. target values, check/uncheck settings, and tap "Confirm & Execute Safe Restore".',
      'Safety sequence enforced automatically: (1) One-time confirmation token validated, (2) Mandatory encrypted Pre-Restore Safety Snapshot created (aborts if incomplete), (3) Optimistic concurrency check right before write, (4) Sequential write + immediate read-back verification, (5) Reverse compensation rollback if a later operation fails, or RECOVERY_REQUIRED persisted if Binder drops mid-restore.',
    ],
  },
  {
    id: 'step-8',
    step: '08',
    title: 'Encrypted Export & Safe Offline Import (.spexport)',
    badge: 'EXPORT / IMPORT',
    summary:
      'Move encrypted checkpoints safely across devices or keep offline archival backups.',
    instructions: [
      'Open Snapshot Detail → "Export Encrypted Archive" (or Settings → Export / Import Encrypted Snapshots).',
      'Select the snapshot, enter a strong password (minimum 8 characters), and choose a destination file via Android SAF picker. Passwords are NEVER stored.',
      'Export packs manifest.json, encrypted-payload.bin (PBKDF2-HMAC-SHA256 + AES-256-GCM), and SHA-256 integrity.json into a .spexport archive.',
      'To import: tap "Select & Validate Archive" to inspect archive validity, device compatibility, and warnings before entering your decryption password.',
      'Security guarantee: Importing saves a local copy into Room without modifying any live settings on your device.',
    ],
    actionLabel: 'Open Export / Import',
    actionRoute: 'ExportImport',
  },
  {
    id: 'step-9',
    step: '09',
    title: 'Biometric Lock, Problem Log & Troubleshooting',
    badge: 'DIAGNOSTICS',
    summary:
      'Protect your local repository and share exact diagnostic reports whenever an unexpected error occurs.',
    instructions: [
      'Biometric / Screen Lock: Enable in Settings → "Biometric / Screen Lock Gate" to require Fingerprint, Face, or Device PIN on app launch.',
      'Problem Log & Crash Recorder: Every JS error, React ErrorBoundary crash, native Kotlin exception, Keystore fault, or Shizuku error is logged locally (with passwords/tokens redacted).',
      'Open Home → "Diagnostics & Problem Log" (or Settings → Problem Log & Bug Report) and tap "Share / Copy Full Problem Report" or "View Raw Text" to copy or share the full diagnostic report.',
      'You can also tap "Share Error Report" directly on any inline error card whenever an operation fails.',
    ],
    actionLabel: 'Open Diagnostics & Problem Log',
    actionRoute: 'Diagnostics',
  },
];

export function UserGuideScreen(): React.JSX.Element {
  const { colors } = useAppTheme();
  const navigation = useNavigation<NativeStackNavigationProp<RootStackParamList>>();
  const [search, setSearch] = useState('');
  const [expandedIds, setExpandedIds] = useState<Record<string, boolean>>({
    'step-1': true,
    'step-2': true,
  });

  const filteredSections = useMemo(() => {
    const q = search.trim().toLowerCase();
    if (!q) return GUIDE_SECTIONS;
    return GUIDE_SECTIONS.filter(
      (sec) =>
        sec.title.toLowerCase().includes(q) ||
        sec.summary.toLowerCase().includes(q) ||
        sec.badge.toLowerCase().includes(q) ||
        sec.instructions.some((line) => line.toLowerCase().includes(q)),
    );
  }, [search]);

  const expandAll = (open: boolean) => {
    const next: Record<string, boolean> = {};
    GUIDE_SECTIONS.forEach((s) => {
      next[s.id] = open;
    });
    setExpandedIds(next);
  };

  const toggleSection = (id: string) => {
    setExpandedIds((prev) => ({ ...prev, [id]: !prev[id] }));
  };

  return (
    <ScreenContainer>
      <HeroCard>
        <View style={styles.rowBetween}>
          <Text style={[typography.titleMedium, { color: colors.heroText }]}>
            Complete Stateprint User Guide
          </Text>
          <StatusBadge label="9 STEPS · A TO Z" tone="info" />
        </View>
        <Text style={[typography.body, { color: colors.heroSubtext, marginTop: spacing.xs }]}>
          Everything you need from initial Shizuku setup and encrypted snapshots to Live Phone Diffs, Safe Restores, .spexport backups, and Problem Reporting.
        </Text>
        <View style={styles.btnRow}>
          <ActionButton
            title="Expand All"
            variant="secondary"
            onPress={() => expandAll(true)}
            style={styles.flex1}
          />
          <ActionButton
            title="Collapse All"
            variant="secondary"
            onPress={() => expandAll(false)}
            style={styles.flex1}
          />
        </View>
      </HeroCard>

      <TextInput
        value={search}
        onChangeText={setSearch}
        placeholder="Search guide (e.g., Shizuku, restore, diff, export, crash)..."
        placeholderTextColor={colors.textMuted}
        style={[
          styles.input,
          {
            color: colors.textPrimary,
            borderColor: colors.borderStrong,
            backgroundColor: colors.surface,
          },
        ]}
      />

      <SectionHeader title={`Guide Chapters (${filteredSections.length})`} />
      {filteredSections.map((sec) => {
        const expanded = search.trim().length > 0 || Boolean(expandedIds[sec.id]);
        return (
          <Card key={sec.id}>
            <Pressable
              onPress={() => toggleSection(sec.id)}
              accessibilityRole="button"
              accessibilityLabel={`Toggle ${sec.title}`}
            >
              <View style={styles.rowBetween}>
                <View style={styles.stepTitleRow}>
                  <View style={[styles.stepPill, { backgroundColor: colors.accentSubtle }]}>
                    <Text style={[typography.label, { color: colors.accent }]}>{sec.step}</Text>
                  </View>
                  <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                    {sec.title}
                  </Text>
                </View>
                <StatusBadge label={sec.badge} tone="accent" />
              </View>
              <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
                {sec.summary}
              </Text>
              <Text style={[typography.caption, { color: colors.accent, marginTop: spacing.xs }]}>
                {expanded ? 'Hide steps ▲' : `Show ${sec.instructions.length} detailed steps ▼`}
              </Text>
            </Pressable>

            {expanded ? (
              <View style={[styles.instructionsBox, { borderTopColor: colors.border }]}>
                {sec.instructions.map((line, i) => (
                  <View key={`${sec.id}-${i}`} style={styles.bulletRow}>
                    <Text style={[typography.caption, { color: colors.accent, fontWeight: '700' }]}>
                      {i + 1}.
                    </Text>
                    <Text style={[typography.body, { color: colors.textPrimary, flex: 1 }]}>
                      {line}
                    </Text>
                  </View>
                ))}
                {sec.actionLabel && sec.actionRoute ? (
                  <ActionButton
                    title={sec.actionLabel}
                    variant="secondary"
                    style={styles.mtSm}
                    onPress={() => navigation.navigate(sec.actionRoute!)}
                  />
                ) : null}
              </View>
            ) : null}
          </Card>
        );
      })}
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
  stepTitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    flex: 1,
  },
  stepPill: {
    paddingHorizontal: spacing.sm,
    paddingVertical: 4,
    borderRadius: radius.sm,
  },
  btnRow: {
    flexDirection: 'row',
    gap: spacing.sm,
    marginTop: spacing.md,
  },
  flex1: { flex: 1 },
  input: {
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm + 2,
    fontSize: 14,
  },
  instructionsBox: {
    marginTop: spacing.sm,
    paddingTop: spacing.sm,
    borderTopWidth: StyleSheet.hairlineWidth,
    gap: spacing.xs + 2,
  },
  bulletRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.sm,
  },
  mtSm: { marginTop: spacing.sm },
});
