import React, { useEffect } from 'react';
import { StatusBar, StyleSheet } from 'react-native';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { ErrorBoundary } from '../components/ErrorBoundary';
import { queryKeys } from '../hooks/useStateprintQueries';
import {
  subscribeNativeEvent,
  subscribeShizukuStatus,
} from '../services/eventSubscriptions';
import { installGlobalJsErrorRecorder } from '../services/diagnosticsRecorder';
import { useAppTheme } from '../theme/useAppTheme';

installGlobalJsErrorRecorder();
import { RootNavigator } from './navigation/RootNavigator';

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
          </QueryClientProvider>
        </ErrorBoundary>
      </SafeAreaProvider>
    </GestureHandlerRootView>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1 },
});
