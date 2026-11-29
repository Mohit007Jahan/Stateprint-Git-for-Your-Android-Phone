import { Platform } from 'react-native';

export type ThemeMode = 'system' | 'light' | 'dark';

export interface ThemeColors {
  readonly background: string;
  readonly surface: string;
  readonly surfaceElevated: string;
  readonly heroBg: string;
  readonly heroBorder: string;
  readonly heroText: string;
  readonly heroSubtext: string;
  readonly border: string;
  readonly borderStrong: string;
  readonly textPrimary: string;
  readonly textSecondary: string;
  readonly textMuted: string;
  readonly accent: string;
  readonly accentSubtle: string;
  readonly accentText: string;
  readonly success: string;
  readonly successSubtle: string;
  readonly warning: string;
  readonly warningSubtle: string;
  readonly danger: string;
  readonly dangerSubtle: string;
  readonly info: string;
  readonly infoSubtle: string;
  readonly codeBg: string;
  readonly shadowColor: string;
}

export const spacing = {
  xs: 4,
  sm: 8,
  md: 16,
  lg: 24,
  xl: 32,
  xxl: 40,
} as const;

export const radius = {
  sm: 8,
  md: 14,
  lg: 18,
  pill: 999,
} as const;

export const lightColors: ThemeColors = {
  background: '#EFF3F8',
  surface: '#FFFFFF',
  surfaceElevated: '#F8FAFC',
  heroBg: '#0B1324',
  heroBorder: '#1E3A5F',
  heroText: '#F8FAFC',
  heroSubtext: '#94A3B8',
  border: '#E2E8F0',
  borderStrong: '#CBD5E1',
  textPrimary: '#0F172A',
  textSecondary: '#475569',
  textMuted: '#64748B',
  accent: '#2563EB',
  accentSubtle: '#EFF6FF',
  accentText: '#FFFFFF',
  success: '#059669',
  successSubtle: '#ECFDF5',
  warning: '#D97706',
  warningSubtle: '#FFFBEB',
  danger: '#DC2626',
  dangerSubtle: '#FEF2F2',
  info: '#0284C7',
  infoSubtle: '#F0F9FF',
  codeBg: '#F1F5F9',
  shadowColor: '#0F172A',
};

export const darkColors: ThemeColors = {
  background: '#080C14',
  surface: '#101725',
  surfaceElevated: '#172133',
  heroBg: '#0E1A30',
  heroBorder: '#1E3A8A',
  heroText: '#F8FAFC',
  heroSubtext: '#94A3B8',
  border: '#1E293B',
  borderStrong: '#334155',
  textPrimary: '#F1F5F9',
  textSecondary: '#94A3B8',
  textMuted: '#64748B',
  accent: '#3B82F6',
  accentSubtle: '#172554',
  accentText: '#FFFFFF',
  success: '#10B981',
  successSubtle: '#064E3B',
  warning: '#F59E0B',
  warningSubtle: '#451A03',
  danger: '#EF4444',
  dangerSubtle: '#450A0A',
  info: '#38BDF8',
  infoSubtle: '#082F49',
  codeBg: '#0B111E',
  shadowColor: '#000000',
};

export const typography = {
  monoFamily: Platform.select({ ios: 'Menlo', android: 'monospace', default: 'monospace' }),
  titleLarge: { fontSize: 24, fontWeight: '800' as const, lineHeight: 30, letterSpacing: -0.4 },
  titleMedium: { fontSize: 17, fontWeight: '700' as const, lineHeight: 23, letterSpacing: -0.2 },
  titleSmall: { fontSize: 15, fontWeight: '600' as const, lineHeight: 20 },
  body: { fontSize: 14, fontWeight: '400' as const, lineHeight: 20 },
  caption: { fontSize: 12, fontWeight: '500' as const, lineHeight: 16 },
  label: {
    fontSize: 11,
    fontWeight: '700' as const,
    letterSpacing: 0.7,
    lineHeight: 14,
  },
} as const;
