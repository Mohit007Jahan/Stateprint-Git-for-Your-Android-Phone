import { useColorScheme } from 'react-native';
import { useAppStore } from '../stores/useAppStore';
import { darkColors, lightColors, type ThemeColors } from './tokens';

export function useAppTheme(): { isDark: boolean; colors: ThemeColors } {
  const systemScheme = useColorScheme();
  const themeMode = useAppStore((s) => s.themeMode);
  const isDark =
    themeMode === 'dark' || (themeMode === 'system' && systemScheme === 'dark');
  return {
    isDark,
    colors: isDark ? darkColors : lightColors,
  };
}
