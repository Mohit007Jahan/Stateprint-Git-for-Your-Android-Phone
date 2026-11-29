import { create } from 'zustand';
import { stateprintBridge } from '../services/stateprintBridge';
import type { SnapshotCategory } from '../types/stateprint';
import type { ThemeMode } from '../theme/tokens';

interface AppUiState {
  readonly hydrated: boolean;
  readonly themeMode: ThemeMode;
  readonly onboardingCompleted: boolean;
  readonly defaultCategories: readonly SnapshotCategory[];
  readonly selectedCompareAId: string | null;
  readonly selectedCompareBId: string | null;
  hydrateFromNative: () => Promise<boolean>;
  setThemeMode: (mode: ThemeMode) => void;
  setOnboardingCompleted: (completed: boolean) => void;
  toggleDefaultCategory: (category: SnapshotCategory) => void;
  setComparePair: (aId: string | null, bId: string | null) => void;
}

function persistPrefs(state: Pick<AppUiState, 'themeMode' | 'onboardingCompleted' | 'defaultCategories'>) {
  stateprintBridge
    .setUiPreferences({
      themeMode: state.themeMode,
      onboardingCompleted: state.onboardingCompleted,
      defaultCategories: state.defaultCategories,
    })
    .catch(() => {});
}

export const useAppStore = create<AppUiState>((set, get) => ({
  hydrated: false,
  themeMode: 'system',
  onboardingCompleted: false,
  defaultCategories: ['SYSTEM_SETTINGS', 'PACKAGES'],
  selectedCompareAId: null,
  selectedCompareBId: null,
  hydrateFromNative: async () => {
    try {
      const prefs = await stateprintBridge.getUiPreferences();
      const validCategories: SnapshotCategory[] =
        prefs.defaultCategories.length > 0
          ? [...prefs.defaultCategories]
          : ['SYSTEM_SETTINGS', 'PACKAGES'];
      set({
        hydrated: true,
        themeMode: prefs.themeMode ?? 'system',
        onboardingCompleted: Boolean(prefs.onboardingCompleted),
        defaultCategories: validCategories,
      });
      return Boolean(prefs.onboardingCompleted);
    } catch {
      set({ hydrated: true });
      return get().onboardingCompleted;
    }
  },
  setThemeMode: (themeMode) => {
    set({ themeMode });
    persistPrefs(get());
  },
  setOnboardingCompleted: (onboardingCompleted) => {
    set({ onboardingCompleted });
    persistPrefs(get());
  },
  toggleDefaultCategory: (category) => {
    const state = get();
    const exists = state.defaultCategories.includes(category);
    if (exists && state.defaultCategories.length === 1) {
      return;
    }
    const next = exists
      ? state.defaultCategories.filter((c) => c !== category)
      : [...state.defaultCategories, category];
    set({ defaultCategories: next });
    persistPrefs(get());
  },
  setComparePair: (selectedCompareAId, selectedCompareBId) =>
    set({ selectedCompareAId, selectedCompareBId }),
}));
