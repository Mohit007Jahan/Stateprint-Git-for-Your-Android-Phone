import React, { useEffect, useState } from 'react';
import { StatusBar, StyleSheet, Text, View } from 'react-native';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ErrorBoundary } from '../components/ErrorBoundary';
import { ActionButton, BrandLogo, Card } from '../components/ui';
import { queryKeys } from '../hooks/useStateprintQueries';
import { installGlobalJsErrorRecorder } from '../services/diagnosticsRecorder';
import {
  subscribeNativeEvent,
  subscribeShizukuStatus,
} from '../services/eventSubscriptions';
import { stateprintBridge } from '../services/stateprintBridge';
import { useAppStore } from '../stores/useAppStore';
import { spacing, typography } from '../theme/tokens';
import { useAppTheme } from '../theme/useAppTheme';
import { RootNavigator } from './navigation/RootNavigator';

installGlobalJsErrorRecorder();

export function createAppQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
        staleTime: 3_000,
      },
    },
  });
}

const defaultQueryClient = createAppQueryClient();

function LiveBridgeSync({
  queryClient,
}: {
  readonly queryClient: QueryClient;
}): null {
  useEffect(() => {
    const refreshBridge = () => {
      queryClient.invalidateQueries({ queryKey: queryKeys.runtimeStatus });
      queryClient.invalidateQueries({ queryKey: queryKeys.capabilities });
    };
    const u1 = subscribeShizukuStatus(refreshBridge);
    const u2 = subscribeNativeEvent('PrivilegedServiceConnected', refreshBridge);
    const u3 = subscribeNativeEvent('PrivilegedServiceDisconnected', refreshBridge);
    return () => {
      u1();
      u2();
      u3();
    };
  }, [queryClient]);
  return null;
}

function BiometricGate(): React.JSX.Element | null {
  const { colors } = useAppTheme();
  const {
    hydrated,
    onboardingCompleted,
    biometricLockEnabled,
    unlockedForSession,
    setUnlockedForSession,
  } = useAppStore();
  const [authError, setAuthError] = useState<string | null>(null);
  const [authenticating, setAuthenticating] = useState(false);

  const locked =
    hydrated && onboardingCompleted && biometricLockEnabled && !unlockedForSession;

  const triggerUnlock = React.useCallback(async () => {
    setAuthenticating(true);
    setAuthError(null);
    try {
      const ok = await stateprintBridge.authenticateBiometric(
        'Authenticate to view encrypted snapshots and restore controls',
      );
      if (ok) {
        setUnlockedForSession(true);
      }
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Authentication required.');
    } finally {
      setAuthenticating(false);
    }
  }, [setUnlockedForSession]);

  useEffect(() => {
    if (locked && !authenticating) {
      triggerUnlock();
    }
    // Only auto-trigger when lock becomes active.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [locked]);

  if (!locked) return null;

  return (
    <View
      style={[
        StyleSheet.absoluteFill,
        styles.lockOverlay,
        { backgroundColor: colors.background },
      ]}
    >
      <BrandLogo size={68} />
      <Text style={[typography.titleLarge, { color: colors.textPrimary, marginTop: spacing.md }]}>
        Stateprint Locked
      </Text>
      <Text
        style={[
          typography.body,
          { color: colors.textSecondary, textAlign: 'center', marginTop: spacing.xs },
        ]}
      >
        Biometric / Screen Lock protection is active for your encrypted snapshots.
      </Text>
      {authError ? (
        <Card style={{ marginTop: spacing.md, borderColor: colors.danger, backgroundColor: colors.dangerSubtle }}>
          <Text style={[typography.caption, { color: colors.danger }]}>{authError}</Text>
        </Card>
      ) : null}
      <ActionButton
        title={authenticating ? 'Waiting for Verification...' : 'Unlock Stateprint'}
        disabled={authenticating}
        onPress={triggerUnlock}
        style={styles.unlockBtn}
      />
    </View>
  );
}

export function AppRoot({
  queryClient = defaultQueryClient,
}: {
  readonly queryClient?: QueryClient;
}): React.JSX.Element {
  const { isDark } = useAppTheme();

  return (
    <GestureHandlerRootView style={styles.root}>
      <SafeAreaProvider>
        <ErrorBoundary>
          <QueryClientProvider client={queryClient}>
            <LiveBridgeSync queryClient={queryClient} />
            <StatusBar barStyle={isDark ? 'light-content' : 'dark-content'} />
            <RootNavigator />
            <BiometricGate />
          </QueryClientProvider>
        </ErrorBoundary>
      </SafeAreaProvider>
    </GestureHandlerRootView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
  lockOverlay: {
    zIndex: 999,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.lg,
  },
  unlockBtn: {
    marginTop: spacing.lg,
    width: '100%',
  },
});
