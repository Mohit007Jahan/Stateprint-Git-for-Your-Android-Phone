import React from 'react';
import { fireEvent, render, waitFor } from '@testing-library/react-native';
import App from '../App';
import { useAppStore } from '../src/stores/useAppStore';

beforeEach(() => {
  useAppStore.setState({
    themeMode: 'system',
    onboardingCompleted: false,
    defaultCategories: ['SYSTEM_SETTINGS', 'PACKAGES'],
    selectedCompareAId: null,
    selectedCompareBId: null,
  });
});

test('navigates from Splash through Onboarding to Dashboard with real device metadata', async () => {
  const { getByText } = render(<App />);

  await waitFor(() => {
    expect(getByText('Welcome to Stateprint')).toBeTruthy();
  });

  fireEvent.press(getByText('Continue to Dashboard'));

  await waitFor(() => {
    expect(getByText('Create Snapshot')).toBeTruthy();
    expect(getByText('Google')).toBeTruthy();
    expect(getByText('Pixel 6')).toBeTruthy();
  });
});
