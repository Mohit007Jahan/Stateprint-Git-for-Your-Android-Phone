import React from 'react';
import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, waitFor } from '@testing-library/react-native';
import { AppRoot } from '../../src/app/App';
import NativeStateprint from '../../specs/NativeStateprint';
import { stateprintBridge } from '../../src/services/stateprintBridge';
import { useAppStore } from '../../src/stores/useAppStore';

let testQueryClient: QueryClient;

beforeEach(() => {
  jest.clearAllMocks();
  jest.spyOn(NativeStateprint, 'getUiPreferences').mockResolvedValue(
    JSON.stringify({
      themeMode: 'light',
      onboardingCompleted: true,
      defaultCategories: ['SYSTEM_SETTINGS', 'PACKAGES'],
    }),
  );
  testQueryClient = new QueryClient({
    defaultOptions: {
      queries: {
        retry: false,
        staleTime: 0,
        gcTime: 0,
      },
    },
  });
  useAppStore.setState({
    themeMode: 'light',
    onboardingCompleted: true,
    defaultCategories: ['SYSTEM_SETTINGS', 'PACKAGES'],
    selectedCompareAId: null,
    selectedCompareBId: null,
  });
});

afterEach(() => {
  testQueryClient.clear();
});

test('validates CreateSnapshot form before navigation', async () => {
  const { getByText, getByLabelText } = render(
    <AppRoot queryClient={testQueryClient} />,
  );

  await waitFor(() => {
    expect(getByText('Create Snapshot')).toBeTruthy();
  });

  fireEvent.press(getByText('Create Snapshot'));

  await waitFor(() => {
    expect(getByLabelText('Snapshot name')).toBeTruthy();
  });

  fireEvent.press(getByLabelText('Start capturing encrypted snapshot'));
  expect(getByText('Enter a snapshot name before capturing.')).toBeTruthy();
});

test('shows ErrorStateView when runtime status fails', async () => {
  const spy = jest
    .spyOn(stateprintBridge, 'getRuntimeStatus')
    .mockRejectedValue({
      code: 'SHIZUKU_BINDER_DEAD',
      message: 'Binder died',
      userFriendlyMessage: 'The Shizuku Binder connection was lost. Reconnect to Shizuku before continuing privileged operations.',
    });

  const { getByText } = render(<AppRoot queryClient={testQueryClient} />);

  await waitFor(() => {
    expect(getByText('Operation unavailable')).toBeTruthy();
  });

  spy.mockRestore();
});

test('opens Complete User Guide from Dashboard and searches chapters', async () => {
  const { getByText, getByPlaceholderText } = render(
    <AppRoot queryClient={testQueryClient} />,
  );

  await waitFor(() => {
    expect(getByText('Complete Step-by-Step User Guide')).toBeTruthy();
  });

  fireEvent.press(getByText('Complete Step-by-Step User Guide'));

  await waitFor(() => {
    expect(getByText('Complete Stateprint User Guide')).toBeTruthy();
  });

  fireEvent.changeText(
    getByPlaceholderText('Search guide (e.g., Shizuku, restore, diff, export, crash)...'),
    'spexport',
  );
  expect(getByText('Encrypted Export & Safe Offline Import (.spexport)')).toBeTruthy();
});
