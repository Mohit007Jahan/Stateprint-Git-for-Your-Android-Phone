import React, { useEffect } from 'react';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import type { RootStackParamList } from '../../app/navigation/types';
import { BrandLogo } from '../../components/ui';
import { useAppStore } from '../../stores/useAppStore';
import { spacing, typography } from '../../theme/tokens';
import { useAppTheme } from '../../theme/useAppTheme';
import { stateprintBridge } from '../../services/stateprintBridge';

type Props = NativeStackScreenProps<RootStackParamList, 'Splash'>;

export function SplashScreen({ navigation }: Props): React.JSX.Element {
  const { colors } = useAppTheme();
  const hydrateFromNative = useAppStore((s) => s.hydrateFromNative);

  useEffect(() => {
    let active = true;
    Promise.all([
      hydrateFromNative(),
      stateprintBridge.getRuntimeStatus().catch(() => null),
    ]).then(([completed]) => {
      if (!active) return;
      navigation.replace(completed ? 'MainTabs' : 'Onboarding');
    });
    return () => {
      active = false;
    };
  }, [hydrateFromNative, navigation]);

  return (
    <View style={[styles.container, { backgroundColor: colors.background }]}>
      <BrandLogo size={76} />
      <Text style={[typography.titleLarge, { color: colors.textPrimary, marginTop: spacing.md }]}>
        Stateprint
      </Text>
      <Text style={[typography.body, { color: colors.textSecondary, marginTop: spacing.xs }]}>
        Git for Your Android Phone
      </Text>
      <ActivityIndicator
        size="small"
        color={colors.accent}
        style={styles.spinner}
        accessibilityLabel="Initializing Stateprint runtime"
      />
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    padding: spacing.lg,
  },
  spinner: {
    marginTop: spacing.lg,
  },
});
