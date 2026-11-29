import React, { useContext, useMemo } from 'react';
import { View } from 'react-native';
import { DarkTheme, DefaultTheme, NavigationContainer } from '@react-navigation/native';
import { createBottomTabNavigator } from '@react-navigation/bottom-tabs';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { SafeAreaInsetsContext } from 'react-native-safe-area-context';
import type { MainTabParamList, RootStackParamList } from './types';
import { useAppTheme } from '../../theme/useAppTheme';
import { SplashScreen } from '../../features/onboarding/SplashScreen';
import { OnboardingScreen } from '../../features/onboarding/OnboardingScreen';
import { DashboardScreen } from '../../features/dashboard/DashboardScreen';
import { HistoryScreen } from '../../features/history/HistoryScreen';
import { CompareScreen } from '../../features/comparison/CompareScreen';
import { DeviceScreen } from '../../features/applications/DeviceScreen';
import { SettingsScreen } from '../../features/settings/SettingsScreen';
import { ConnectionScreen } from '../../features/connection/ConnectionScreen';
import { CreateSnapshotScreen } from '../../features/snapshots/CreateSnapshotScreen';
import { CaptureProgressScreen } from '../../features/snapshots/CaptureProgressScreen';
import { SnapshotDetailScreen } from '../../features/snapshots/SnapshotDetailScreen';
import { RestorePreviewScreen } from '../../features/restore/RestorePreviewScreen';
import { RestoreExecutionScreen } from '../../features/restore/RestoreExecutionScreen';
import { RestoreReportScreen } from '../../features/restore/RestoreReportScreen';
import { AppOpsScreen } from '../../features/appops/AppOpsScreen';
import { ExportImportScreen } from '../../features/export/ExportImportScreen';
import { PrivacyScreen } from '../../features/settings/PrivacyScreen';
import { DiagnosticsScreen } from '../../features/settings/DiagnosticsScreen';
import { UserGuideScreen } from '../../features/guide/UserGuideScreen';
import { AboutLicensesScreen } from '../../features/settings/AboutLicensesScreen';

const Stack = createNativeStackNavigator<RootStackParamList>();
const Tab = createBottomTabNavigator<MainTabParamList>();

function TabGlyph({
  kind,
  color,
  focused,
}: {
  readonly kind: 'home' | 'history' | 'compare' | 'device' | 'settings';
  readonly color: string;
  readonly focused: boolean;
}): React.JSX.Element {
  const stroke = focused ? 2 : 1.6;
  if (kind === 'home') {
    return (
      <View style={{ width: 20, height: 20, alignItems: 'center', justifyContent: 'center' }}>
        <View
          style={{
            position: 'absolute',
            top: 2,
            left: 2,
            width: 11,
            height: 11,
            borderRadius: 3,
            borderWidth: stroke,
            borderColor: color,
            opacity: 0.65,
          }}
        />
        <View
          style={{
            position: 'absolute',
            bottom: 2,
            right: 2,
            width: 12,
            height: 12,
            borderRadius: 3,
            borderWidth: stroke,
            borderColor: color,
            backgroundColor: focused ? color : 'transparent',
            opacity: focused ? 0.95 : 1,
          }}
        />
      </View>
    );
  }
  if (kind === 'history') {
    return (
      <View style={{ width: 20, height: 20, alignItems: 'center', justifyContent: 'center' }}>
        <View style={{ width: stroke, height: 14, backgroundColor: color, borderRadius: 2 }} />
        <View
          style={{
            position: 'absolute',
            top: 2,
            width: 7,
            height: 7,
            borderRadius: 99,
            borderWidth: stroke,
            borderColor: color,
            backgroundColor: focused ? color : 'transparent',
          }}
        />
        <View
          style={{
            position: 'absolute',
            bottom: 2,
            width: 7,
            height: 7,
            borderRadius: 99,
            borderWidth: stroke,
            borderColor: color,
          }}
        />
      </View>
    );
  }
  if (kind === 'compare') {
    return (
      <View style={{ width: 20, height: 20, flexDirection: 'row', alignItems: 'center', justifyContent: 'center', gap: 3 }}>
        <View
          style={{
            width: 7,
            height: 14,
            borderRadius: 2,
            borderWidth: stroke,
            borderColor: color,
          }}
        />
        <View
          style={{
            width: 7,
            height: 14,
            borderRadius: 2,
            borderWidth: stroke,
            borderColor: color,
            backgroundColor: focused ? color : 'transparent',
          }}
        />
      </View>
    );
  }
  if (kind === 'device') {
    return (
      <View style={{ width: 20, height: 20, alignItems: 'center', justifyContent: 'center' }}>
        <View
          style={{
            width: 12,
            height: 17,
            borderRadius: 3,
            borderWidth: stroke,
            borderColor: color,
            alignItems: 'center',
            justifyContent: 'flex-end',
            paddingBottom: 2,
          }}
        >
          <View style={{ width: 4, height: 2, borderRadius: 1, backgroundColor: color }} />
        </View>
      </View>
    );
  }
  return (
    <View style={{ width: 20, height: 20, alignItems: 'center', justifyContent: 'center' }}>
      <View
        style={{
          width: 15,
          height: 15,
          borderRadius: 99,
          borderWidth: stroke,
          borderColor: color,
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <View style={{ width: 5, height: 5, borderRadius: 99, backgroundColor: color }} />
      </View>
    </View>
  );
}

function MainTabsNavigator(): React.JSX.Element {
  const { colors } = useAppTheme();
  const insets = useContext(SafeAreaInsetsContext);
  const bottomInset = Math.max(insets?.bottom ?? 0, 8);

  return (
    <Tab.Navigator
      screenOptions={{
        headerStyle: { backgroundColor: colors.surface },
        headerShadowVisible: false,
        headerTintColor: colors.textPrimary,
        tabBarStyle: {
          backgroundColor: colors.surface,
          borderTopColor: colors.border,
          borderTopWidth: 1,
          height: 56 + bottomInset,
          paddingBottom: bottomInset,
          paddingTop: 6,
        },
        tabBarLabelStyle: {
          fontSize: 11,
          fontWeight: '600',
        },
        tabBarActiveTintColor: colors.accent,
        tabBarInactiveTintColor: colors.textMuted,
      }}
    >
      <Tab.Screen
        name="Home"
        component={DashboardScreen}
        options={{
          title: 'Home',
          tabBarIcon: ({ color, focused }) => (
            <TabGlyph kind="home" color={color} focused={focused} />
          ),
        }}
      />
      <Tab.Screen
        name="History"
        component={HistoryScreen}
        options={{
          title: 'History',
          tabBarIcon: ({ color, focused }) => (
            <TabGlyph kind="history" color={color} focused={focused} />
          ),
        }}
      />
      <Tab.Screen
        name="Compare"
        component={CompareScreen}
        options={{
          title: 'Compare',
          tabBarIcon: ({ color, focused }) => (
            <TabGlyph kind="compare" color={color} focused={focused} />
          ),
        }}
      />
      <Tab.Screen
        name="Device"
        component={DeviceScreen}
        options={{
          title: 'Device',
          tabBarIcon: ({ color, focused }) => (
            <TabGlyph kind="device" color={color} focused={focused} />
          ),
        }}
      />
      <Tab.Screen
        name="Settings"
        component={SettingsScreen}
        options={{
          title: 'Settings',
          tabBarIcon: ({ color, focused }) => (
            <TabGlyph kind="settings" color={color} focused={focused} />
          ),
        }}
      />
    </Tab.Navigator>
  );
}

export function RootNavigator(): React.JSX.Element {
  const { isDark, colors } = useAppTheme();

  const navTheme = useMemo(
    () => ({
      ...(isDark ? DarkTheme : DefaultTheme),
      colors: {
        ...(isDark ? DarkTheme.colors : DefaultTheme.colors),
        primary: colors.accent,
        background: colors.background,
        card: colors.surface,
        text: colors.textPrimary,
        border: colors.border,
        notification: colors.danger,
      },
    }),
    [colors, isDark],
  );

  return (
    <NavigationContainer theme={navTheme}>
      <Stack.Navigator
        initialRouteName="Splash"
        screenOptions={{
          headerStyle: { backgroundColor: colors.surface },
          headerShadowVisible: false,
          headerTintColor: colors.textPrimary,
          contentStyle: { backgroundColor: colors.background },
        }}
      >
        <Stack.Screen
          name="Splash"
          component={SplashScreen}
          options={{ headerShown: false }}
        />
        <Stack.Screen
          name="Onboarding"
          component={OnboardingScreen}
          options={{ title: 'Welcome to Stateprint' }}
        />
        <Stack.Screen
          name="MainTabs"
          component={MainTabsNavigator}
          options={{ headerShown: false }}
        />
        <Stack.Screen
          name="Connection"
          component={ConnectionScreen}
          options={{ title: 'Shizuku Connection' }}
        />
        <Stack.Screen
          name="CreateSnapshot"
          component={CreateSnapshotScreen}
          options={{ title: 'Create Snapshot' }}
        />
        <Stack.Screen
          name="CaptureProgress"
          component={CaptureProgressScreen}
          options={{ title: 'Capturing Snapshot' }}
        />
        <Stack.Screen
          name="SnapshotDetail"
          component={SnapshotDetailScreen}
          options={{ title: 'Snapshot Details' }}
        />
        <Stack.Screen
          name="RestorePreview"
          component={RestorePreviewScreen}
          options={{ title: 'Restore Preview' }}
        />
        <Stack.Screen
          name="RestoreExecution"
          component={RestoreExecutionScreen}
          options={{ title: 'Executing Restore' }}
        />
        <Stack.Screen
          name="RestoreReport"
          component={RestoreReportScreen}
          options={{ title: 'Restore Report' }}
        />
        <Stack.Screen
          name="AppOps"
          component={AppOpsScreen}
          options={{ title: 'AppOps Inspector' }}
        />
        <Stack.Screen
          name="ExportImport"
          component={ExportImportScreen}
          options={{ title: 'Export & Import' }}
        />
        <Stack.Screen
          name="Privacy"
          component={PrivacyScreen}
          options={{ title: 'Privacy & Encryption' }}
        />
        <Stack.Screen
          name="Diagnostics"
          component={DiagnosticsScreen}
          options={{ title: 'Diagnostics & Problem Log' }}
        />
        <Stack.Screen
          name="UserGuide"
          component={UserGuideScreen}
          options={{ title: 'Complete User Guide' }}
        />
        <Stack.Screen
          name="AboutLicenses"
          component={AboutLicensesScreen}
          options={{ title: 'About & Licenses' }}
        />
      </Stack.Navigator>
    </NavigationContainer>
  );
}
