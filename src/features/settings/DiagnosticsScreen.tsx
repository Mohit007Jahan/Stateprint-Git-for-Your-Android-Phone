import React, { useCallback, useMemo, useState } from 'react';
import { Pressable, Share, StyleSheet, Text, View } from 'react-native';
import { useFocusEffect } from '@react-navigation/native';
import {
  ActionButton,
  Card,
  ErrorStateView,
  HeroCard,
  KeyValueRow,
  LoadingStateView,
  ScreenContainer,
  SectionHeader,
  StatusBadge,
} from '../../components/ui';
import { normalizeBridgeError } from '../../constants/errors';
import {
  clearRecordedProblems,
  formatProblemReport,
  mergeProblems,
  useJsProblems,
} from '../../services/diagnosticsRecorder';
import { stateprintBridge } from '../../services/stateprintBridge';
import { radius, spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import type {
  CapabilityReport,
  DiagnosticsReport,
  RuntimeStatus,
} from '../../types/stateprint';

export function DiagnosticsScreen(): React.JSX.Element {
  const { colors } = useAppTheme();
  const jsProblems = useJsProblems();
  const [report, setReport] = useState<DiagnosticsReport | null>(null);
  const [runtime, setRuntime] = useState<RuntimeStatus | null>(null);
  const [capabilities, setCapabilities] = useState<CapabilityReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const [showRawText, setShowRawText] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    setErrorMsg(null);
    try {
      const [diagRes, runtimeRes, capRes] = await Promise.all([
        stateprintBridge.getDiagnosticsReport(),
        stateprintBridge.getRuntimeStatus().catch(() => null),
        stateprintBridge.getCapabilityReport().catch(() => null),
      ]);
      setReport(diagRes);
      setRuntime(runtimeRes);
      setCapabilities(capRes);
    } catch (err) {
      setErrorMsg(normalizeBridgeError(err).userFriendlyMessage);
    } finally {
      setLoading(false);
    }
  }, []);

  const onFocusRef = React.useRef<() => void>(() => {});
  onFocusRef.current = load;

  useFocusEffect(
    useCallback(() => {
      onFocusRef.current();
    }, []),
  );

  const problems = useMemo(
    () => mergeProblems(report?.nativeEvents, jsProblems),
    [jsProblems, report?.nativeEvents],
  );

  const fullReportText = useMemo(
    () =>
      formatProblemReport({
        runtime,
        diagnostics: report,
        capabilities,
        problems,
      }),
    [capabilities, problems, report, runtime],
  );

  const handleShareReport = async () => {
    await Share.share({
      title: 'Stateprint Problem & Diagnostic Report',
      message: fullReportText,
    }).catch(() => {});
  };

  if (loading) {
    return (
      <ScreenContainer>
        <LoadingStateView message="Collecting runtime diagnostics and recorded problems..." />
      </ScreenContainer>
    );
  }

  if (errorMsg || !report) {
    return (
      <ScreenContainer>
        <ErrorStateView message={errorMsg ?? 'Unavailable'} onRetry={load} />
      </ScreenContainer>
    );
  }

  return (
    <ScreenContainer>
      <HeroCard>
        <View style={styles.rowBetween}>
          <Text style={[typography.titleMedium, { color: colors.heroText }]}>
            Problem Log & Diagnostics
          </Text>
          <StatusBadge
            label={problems.length === 0 ? '0 PROBLEMS' : `${problems.length} ISSUE(S)`}
            tone={problems.length === 0 ? 'success' : 'danger'}
          />
        </View>
        <Text style={[typography.body, { color: colors.heroSubtext, marginTop: spacing.xs }]}>
          Every JS error, bridge failure, native Kotlin exception, and crash is recorded locally here. Share the full report directly so we can diagnose any issue.
        </Text>
        <ActionButton
          title="Share / Copy Full Problem Report"
          onPress={handleShareReport}
          style={styles.mtMd}
        />
        <View style={styles.btnRow}>
          <ActionButton
            title={showRawText ? 'Hide Raw Text' : 'View Raw Text'}
            variant="secondary"
            onPress={() => setShowRawText((v) => !v)}
            style={styles.flex1}
          />
          <ActionButton
            title="Clear Log"
            variant="secondary"
            disabled={problems.length === 0}
            onPress={() => clearRecordedProblems()}
            style={styles.flex1}
          />
        </View>
      </HeroCard>

      {showRawText ? (
        <Card>
          <Text style={[typography.label, { color: colors.textMuted, marginBottom: spacing.xs }]}>
            SELECTABLE REPORT TEXT (LONG-PRESS TO COPY ALL)
          </Text>
          <Text
            selectable
            style={[
              typography.caption,
              {
                color: colors.textPrimary,
                fontFamily: typography.monoFamily,
                backgroundColor: colors.codeBg,
                padding: spacing.sm,
                borderRadius: radius.sm,
              },
            ]}
          >
            {fullReportText}
          </Text>
        </Card>
      ) : null}

      <SectionHeader
        title={`Recorded Problems (${problems.length})`}
        rightAction={
          <ActionButton title="Refresh" variant="secondary" onPress={load} />
        }
      />

      {problems.length === 0 ? (
        <Card>
          <Text style={[typography.body, { color: colors.textSecondary }]}>
            No runtime errors, bridge rejections, or crashes recorded so far.
          </Text>
        </Card>
      ) : (
        problems.map((p) => {
          const expanded = expandedId === p.id;
          return (
            <Pressable
              key={p.id}
              onPress={() => setExpandedId(expanded ? null : p.id)}
            >
              <Card
                style={
                  p.level === 'CRASH'
                    ? { borderColor: colors.danger, backgroundColor: colors.dangerSubtle }
                    : undefined
                }
              >
                <View style={styles.rowBetween}>
                  <Text style={[typography.titleSmall, { color: colors.textPrimary, flex: 1 }]}>
                    {p.source}
                  </Text>
                  <StatusBadge
                    label={`${p.origin} · ${p.code}`}
                    tone={p.level === 'CRASH' || p.level === 'ERROR' ? 'danger' : 'warning'}
                  />
                </View>
                <Text
                  selectable
                  style={[typography.body, { color: colors.textPrimary, marginTop: spacing.xs }]}
                >
                  {p.message}
                </Text>
                <Text style={[typography.caption, { color: colors.textMuted, marginTop: spacing.xs }]}>
                  {new Date(p.timestamp).toLocaleString()}
                  {p.stackTrace ? (expanded ? ' · Tap to hide stack' : ' · Tap for stack trace') : ''}
                </Text>
                {expanded && p.stackTrace ? (
                  <Text
                    selectable
                    style={[
                      typography.caption,
                      {
                        color: colors.textSecondary,
                        fontFamily: typography.monoFamily,
                        backgroundColor: colors.codeBg,
                        padding: spacing.sm,
                        borderRadius: radius.sm,
                        marginTop: spacing.sm,
                      },
                    ]}
                  >
                    {p.stackTrace}
                  </Text>
                ) : null}
              </Card>
            </Pressable>
          );
        })
      )}

      <SectionHeader title="System & Storage Health" />
      <Card>
        <KeyValueRow label="App Version" value={report.appVersion} mono />
        <KeyValueRow label="Android SDK" value={String(report.sdkLevel)} mono />
        <KeyValueRow label="Process UID" value={String(report.processUid)} mono />
        <KeyValueRow
          label="Keystore Available"
          value={report.keystoreAvailable ? 'Yes' : 'No'}
        />
        <KeyValueRow
          label="Room Schema Version"
          value={String(report.databaseSchemaVersion)}
          mono
        />
        <KeyValueRow
          label="Stored Snapshots"
          value={String(report.snapshotCount)}
          mono
        />
        <KeyValueRow
          label="Interrupted Restores"
          value={String(report.interruptedRestoreCount)}
          mono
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
  mtMd: { marginTop: spacing.md },
  btnRow: { flexDirection: 'row', gap: spacing.sm, marginTop: spacing.sm },
  flex1: { flex: 1 },
});
