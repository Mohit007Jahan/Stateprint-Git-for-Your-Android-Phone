import React, { useContext } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
  type StyleProp,
  type ViewStyle,
} from 'react-native';
import { SafeAreaInsetsContext } from 'react-native-safe-area-context';
import { shareQuickProblemReport } from '../services/diagnosticsRecorder';
import { radius, spacing, typography } from '../theme/tokens';
import { useAppTheme } from '../theme/useAppTheme';

export type BadgeTone = 'neutral' | 'accent' | 'success' | 'warning' | 'danger' | 'info';

export function useSafeBottomPadding(extra: number = spacing.lg): number {
  const insets = useContext(SafeAreaInsetsContext);
  return Math.max(insets?.bottom ?? 0, 16) + extra;
}

export function BrandLogo({ size = 44 }: { readonly size?: number }): React.JSX.Element {
  const s = size / 44;
  return (
    <View
      style={{
        width: size,
        height: size,
        borderRadius: 12 * s,
        backgroundColor: '#0B1324',
        borderWidth: 1.5,
        borderColor: '#1E3A8A',
        alignItems: 'center',
        justifyContent: 'center',
        overflow: 'hidden',
      }}
    >
      {/* Back snapshot layer */}
      <View
        style={{
          position: 'absolute',
          top: 8 * s,
          left: 8 * s,
          width: 21 * s,
          height: 19 * s,
          borderRadius: 4 * s,
          borderWidth: 1.5,
          borderColor: 'rgba(56, 189, 248, 0.7)',
          backgroundColor: 'rgba(56, 189, 248, 0.14)',
        }}
      />
      {/* Front verified snapshot plate */}
      <View
        style={{
          position: 'absolute',
          bottom: 8 * s,
          right: 8 * s,
          width: 21 * s,
          height: 19 * s,
          borderRadius: 4 * s,
          borderWidth: 1.5,
          borderColor: '#E0F2FE',
          backgroundColor: '#2563EB',
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <View
          style={{
            width: 7 * s,
            height: 7 * s,
            borderRadius: 99,
            backgroundColor: '#10B981',
            borderWidth: 1.5,
            borderColor: '#FFFFFF',
          }}
        />
      </View>
    </View>
  );
}

export function ScreenContainer({
  children,
  scrollable = true,
  style,
}: {
  readonly children: React.ReactNode;
  readonly scrollable?: boolean;
  readonly style?: StyleProp<ViewStyle>;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  const bottomPad = useSafeBottomPadding(spacing.xl);

  if (!scrollable) {
    return (
      <View
        style={[
          styles.flex,
          { backgroundColor: colors.background, paddingBottom: Math.max(bottomPad - spacing.xl, 0) },
          style,
        ]}
      >
        {children}
      </View>
    );
  }
  return (
    <ScrollView
      style={[styles.flex, { backgroundColor: colors.background }]}
      contentContainerStyle={[styles.scrollContent, { paddingBottom: bottomPad }, style]}
      keyboardShouldPersistTaps="handled"
      showsVerticalScrollIndicator={false}
    >
      {children}
    </ScrollView>
  );
}

export function Card({
  children,
  style,
}: {
  readonly children: React.ReactNode;
  readonly style?: StyleProp<ViewStyle>;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <View
      style={[
        styles.card,
        {
          backgroundColor: colors.surface,
          borderColor: colors.border,
          shadowColor: colors.shadowColor,
        },
        style,
      ]}
    >
      {children}
    </View>
  );
}

export function HeroCard({
  children,
  style,
}: {
  readonly children: React.ReactNode;
  readonly style?: StyleProp<ViewStyle>;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <View
      style={[
        styles.heroCard,
        {
          backgroundColor: colors.heroBg,
          borderColor: colors.heroBorder,
        },
        style,
      ]}
    >
      {children}
    </View>
  );
}

export function SectionHeader({
  title,
  rightAction,
}: {
  readonly title: string;
  readonly rightAction?: React.ReactNode;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <View style={styles.sectionHeader}>
      <Text style={[typography.label, { color: colors.textMuted }]}>
        {title.toUpperCase()}
      </Text>
      {rightAction}
    </View>
  );
}

export function StatusBadge({
  label,
  tone = 'neutral',
}: {
  readonly label: string;
  readonly tone?: BadgeTone;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  const palette = {
    neutral: { bg: colors.surfaceElevated, fg: colors.textSecondary, dot: colors.textMuted },
    accent: { bg: colors.accentSubtle, fg: colors.accent, dot: colors.accent },
    success: { bg: colors.successSubtle, fg: colors.success, dot: colors.success },
    warning: { bg: colors.warningSubtle, fg: colors.warning, dot: colors.warning },
    danger: { bg: colors.dangerSubtle, fg: colors.danger, dot: colors.danger },
    info: { bg: colors.infoSubtle, fg: colors.info, dot: colors.info },
  }[tone];

  return (
    <View style={[styles.badge, { backgroundColor: palette.bg }]}>
      <View style={[styles.badgeDot, { backgroundColor: palette.dot }]} />
      <Text style={[typography.label, { color: palette.fg }]}>{label}</Text>
    </View>
  );
}

export function ActionButton({
  title,
  onPress,
  variant = 'primary',
  disabled = false,
  accessibilityLabel,
  style,
}: {
  readonly title: string;
  readonly onPress: () => void;
  readonly variant?: 'primary' | 'secondary' | 'danger';
  readonly disabled?: boolean;
  readonly accessibilityLabel?: string;
  readonly style?: StyleProp<ViewStyle>;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  const bg =
    variant === 'primary'
      ? colors.accent
      : variant === 'danger'
        ? colors.danger
        : colors.surface;
  const borderColor = variant === 'secondary' ? colors.borderStrong : 'transparent';
  const fg = variant === 'secondary' ? colors.textPrimary : colors.accentText;

  return (
    <Pressable
      onPress={onPress}
      disabled={disabled}
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel ?? title}
      style={({ pressed }) => [
        styles.button,
        variant === 'primary' && styles.primaryButtonShadow,
        {
          backgroundColor: bg,
          borderColor,
          borderWidth: variant === 'secondary' ? 1 : 0,
          opacity: disabled ? 0.48 : pressed ? 0.86 : 1,
          transform: [{ scale: pressed && !disabled ? 0.985 : 1 }],
        },
        style,
      ]}
    >
      <Text style={[typography.titleSmall, { color: fg, letterSpacing: 0.1 }]}>{title}</Text>
    </Pressable>
  );
}

export function KeyValueRow({
  label,
  value,
  mono = false,
}: {
  readonly label: string;
  readonly value: string;
  readonly mono?: boolean;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <View style={[styles.kvRow, { borderBottomColor: colors.border }]}>
      <Text style={[typography.body, { color: colors.textSecondary, flex: 1 }]}>
        {label}
      </Text>
      <Text
        selectable
        style={[
          typography.body,
          {
            color: colors.textPrimary,
            fontFamily: mono ? typography.monoFamily : undefined,
            fontWeight: mono ? '600' : '500',
            textAlign: 'right',
            flexShrink: 1,
          },
        ]}
      >
        {value}
      </Text>
    </View>
  );
}

export function LoadingStateView({
  message,
}: {
  readonly message: string;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <Card style={styles.stateBox}>
      <ActivityIndicator size="small" color={colors.accent} />
      <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.sm, textAlign: 'center' }]}>
        {message}
      </Text>
    </Card>
  );
}

export function EmptyStateView({
  title,
  description,
  actionTitle,
  onAction,
}: {
  readonly title: string;
  readonly description: string;
  readonly actionTitle?: string;
  readonly onAction?: () => void;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <Card style={styles.stateBox}>
      <Text style={[typography.titleSmall, { color: colors.textPrimary }]}>{title}</Text>
      <Text
        style={[
          typography.body,
          { color: colors.textSecondary, textAlign: 'center', marginTop: spacing.xs },
        ]}
      >
        {description}
      </Text>
      {actionTitle && onAction ? (
        <ActionButton
          title={actionTitle}
          onPress={onAction}
          variant="secondary"
          style={styles.stateAction}
        />
      ) : null}
    </Card>
  );
}

export function ErrorStateView({
  title = 'Operation unavailable',
  message,
  onRetry,
}: {
  readonly title?: string;
  readonly message: string;
  readonly onRetry?: () => void;
}): React.JSX.Element {
  const { colors } = useAppTheme();
  return (
    <Card
      style={[
        styles.stateBox,
        { borderColor: colors.danger, backgroundColor: colors.dangerSubtle },
      ]}
    >
      <Text style={[typography.titleSmall, { color: colors.danger }]}>{title}</Text>
      <Text
        style={[
          typography.body,
          { color: colors.textPrimary, textAlign: 'center', marginTop: spacing.xs },
        ]}
      >
        {message}
      </Text>
      <View style={styles.errorActions}>
        {onRetry ? (
          <ActionButton
            title="Retry"
            onPress={onRetry}
            variant="secondary"
            style={styles.stateAction}
          />
        ) : null}
        <ActionButton
          title="Share Error Report"
          onPress={() => {
            shareQuickProblemReport(`${title}: ${message}`);
          }}
          variant="secondary"
          style={styles.stateAction}
        />
      </View>
    </Card>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  scrollContent: {
    padding: spacing.md,
    gap: spacing.md,
  },
  card: {
    borderRadius: radius.md,
    borderWidth: 1,
    padding: spacing.md,
    elevation: 1,
    shadowOffset: { width: 0, height: 1 },
    shadowOpacity: 0.05,
    shadowRadius: 4,
  },
  heroCard: {
    borderRadius: radius.lg,
    borderWidth: 1,
    padding: spacing.md + 2,
    elevation: 3,
  },
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginTop: spacing.xs,
  },
  badge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: spacing.sm + 2,
    paddingVertical: 4,
    borderRadius: radius.pill,
    alignSelf: 'flex-start',
  },
  badgeDot: {
    width: 6,
    height: 6,
    borderRadius: 99,
  },
  button: {
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: 13,
    alignItems: 'center',
    justifyContent: 'center',
  },
  primaryButtonShadow: {
    elevation: 2,
  },
  kvRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingVertical: 10,
    borderBottomWidth: StyleSheet.hairlineWidth,
    gap: spacing.md,
  },
  stateBox: {
    alignItems: 'center',
    paddingVertical: spacing.lg,
  },
  stateAction: {
    marginTop: spacing.md,
  },
  errorActions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'center',
    gap: spacing.sm,
  },
});
