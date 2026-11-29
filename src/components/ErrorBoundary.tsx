import React from 'react';
import { Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import {
  recordProblem,
  shareQuickProblemReport,
} from '../services/diagnosticsRecorder';
import { darkColors, radius, spacing, typography } from '../theme/tokens';

interface Props {
  readonly children: React.ReactNode;
}

interface State {
  readonly hasError: boolean;
  readonly message: string;
  readonly stack: string;
}

export class ErrorBoundary extends React.Component<Props, State> {
  public constructor(props: Props) {
    super(props);
    this.state = { hasError: false, message: '', stack: '' };
  }

  public static getDerivedStateFromError(error: Error): State {
    return {
      hasError: true,
      message: error.message || 'An unexpected UI error occurred.',
      stack: error.stack ?? '',
    };
  }

  public override componentDidCatch(error: Error, info: React.ErrorInfo): void {
    recordProblem({
      level: 'CRASH',
      source: 'ReactErrorBoundary',
      code: 'UI_RENDER_CRASH',
      message: error.message || 'React render exception',
      stackTrace: `${error.stack ?? ''}\n${info.componentStack ?? ''}`.trim(),
    });
  }

  private handleReset = (): void => {
    this.setState({ hasError: false, message: '', stack: '' });
  };

  public override render(): React.ReactNode {
    if (this.state.hasError) {
      return (
        <View style={styles.container} accessibilityRole="alert">
          <Text style={styles.title}>Stateprint encountered an error</Text>
          <Text style={styles.message}>{this.state.message}</Text>
          {this.state.stack ? (
            <ScrollView style={styles.stackBox}>
              <Text selectable style={styles.stackText}>
                {this.state.stack.slice(0, 1000)}
              </Text>
            </ScrollView>
          ) : null}
          <View style={styles.actions}>
            <Pressable
              onPress={this.handleReset}
              style={styles.button}
              accessibilityRole="button"
              accessibilityLabel="Recover application view"
            >
              <Text style={styles.buttonText}>Try Again</Text>
            </Pressable>
            <Pressable
              onPress={() => {
                shareQuickProblemReport(
                  `UI Crash: ${this.state.message}\n${this.state.stack}`,
                );
              }}
              style={[styles.button, styles.secondaryBtn]}
              accessibilityRole="button"
              accessibilityLabel="Share crash report"
            >
              <Text style={styles.buttonText}>Share / Copy Problem Report</Text>
            </Pressable>
          </View>
        </View>
      );
    }
    return this.props.children;
  }
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: darkColors.background,
    justifyContent: 'center',
    alignItems: 'center',
    padding: spacing.lg,
  },
  title: {
    ...typography.titleMedium,
    color: darkColors.textPrimary,
    marginBottom: spacing.sm,
  },
  message: {
    ...typography.body,
    color: darkColors.textSecondary,
    textAlign: 'center',
    marginBottom: spacing.md,
  },
  stackBox: {
    maxHeight: 180,
    width: '100%',
    backgroundColor: darkColors.surface,
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: darkColors.border,
    padding: spacing.sm,
    marginBottom: spacing.lg,
  },
  stackText: {
    ...typography.caption,
    fontFamily: typography.monoFamily,
    color: darkColors.textMuted,
  },
  actions: {
    width: '100%',
    gap: spacing.sm,
  },
  button: {
    backgroundColor: darkColors.accent,
    paddingHorizontal: spacing.lg,
    paddingVertical: spacing.sm + 4,
    borderRadius: radius.md,
    alignItems: 'center',
  },
  secondaryBtn: {
    backgroundColor: darkColors.surfaceElevated,
    borderWidth: 1,
    borderColor: darkColors.borderStrong,
  },
  buttonText: {
    ...typography.titleSmall,
    color: darkColors.accentText,
  },
});
