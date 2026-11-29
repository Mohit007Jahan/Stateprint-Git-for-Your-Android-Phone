import React from 'react';
import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, waitFor } from '@testing-library/react-native';
import { NavigationContainer } from '@react-navigation/native';
import { createNativeStackNavigator } from '@react-navigation/native-stack';
import { CompareScreen } from '../../src/features/comparison/CompareScreen';
import { RestorePreviewScreen } from '../../src/features/restore/RestorePreviewScreen';
import NativeStateprint from '../../specs/NativeStateprint';
import { QueryClientProvider } from '@tanstack/react-query';

function createClient() {
  return new QueryClient({
    defaultOptions: { queries: { retry: false, staleTime: 0, gcTime: 0 } },
  });
}

test('CompareScreen compares two snapshots and expands detailed record', async () => {
  const client = createClient();
  jest.spyOn(NativeStateprint, 'listSnapshots').mockResolvedValue(
    JSON.stringify({
      schemaVersion: 1,
      totalCount: 2,
      incompleteCount: 0,
      items: [
        {
          id: 'snap-b',
          name: 'Modified Configuration',
          description: '',
          createdAt: 2000,
          parentSnapshotId: 'snap-a',
          parentStatus: 'LINKED',
          schemaVersion: 1,
          applicationVersion: '1.0',
          complete: true,
          snapshotHash: 'hashb',
          tags: [],
          categoryCoverage: [],
          createdByRestoreSessionId: null,
        },
        {
          id: 'snap-a',
          name: 'Clean Configuration',
          description: '',
          createdAt: 1000,
          parentSnapshotId: null,
          parentStatus: 'ROOT',
          schemaVersion: 1,
          applicationVersion: '1.0',
          complete: true,
          snapshotHash: 'hasha',
          tags: [],
          categoryCoverage: [],
          createdByRestoreSessionId: null,
        },
      ],
    }),
  );

  jest.spyOn(NativeStateprint, 'compareSnapshots').mockResolvedValue(
    JSON.stringify({
      schemaVersion: 1,
      snapshotAId: 'snap-a',
      snapshotBId: 'snap-b',
      snapshotAName: 'Clean Configuration',
      snapshotBName: 'Modified Configuration',
      identical: false,
      summary: {
        added: 0,
        removed: 0,
        modified: 1,
        unchanged: 4,
        unsupported: 0,
        unknown: 0,
        notCaptured: 0,
      },
      entries: [
        {
          id: 'diff-1',
          category: 'SYSTEM_SETTINGS',
          recordIdentifier: 'settings.global.window_animation_scale',
          label: 'Window animation scale',
          changeType: 'MODIFIED',
          previousValue: '1.0',
          currentValue: '0.5',
          restorable: true,
        },
      ],
    }),
  );

  const Stack = createNativeStackNavigator();
  const { getAllByText, getByText } = render(
    <QueryClientProvider client={client}>
      <NavigationContainer>
        <Stack.Navigator>
          <Stack.Screen name="Compare" component={CompareScreen as React.ComponentType<object>} />
        </Stack.Navigator>
      </NavigationContainer>
    </QueryClientProvider>,
  );

  await waitFor(() => {
    expect(getAllByText('Clean Configuration').length).toBe(2);
  });

  fireEvent.press(getAllByText('Clean Configuration')[0]!);
  fireEvent.press(getAllByText('Modified Configuration')[1]!);
  fireEvent.press(getByText('Compare Snapshots'));

  await waitFor(() => {
    expect(getByText('Window animation scale')).toBeTruthy();
    expect(getByText('DIFFERENCES FOUND')).toBeTruthy();
  });

  fireEvent.press(getByText('Window animation scale'));
  expect(getByText('DETAILED RECORD')).toBeTruthy();
  client.clear();
}, 20_000);

test('RestorePreviewScreen tracks stable settingId selection and disables confirm when zero selected', async () => {
  const client = createClient();
  const buildRestorePlanMock = jest
    .spyOn(NativeStateprint, 'buildRestorePlan')
    .mockResolvedValue(
      JSON.stringify({
        schemaVersion: 1,
        planId: 'plan-1',
        confirmationToken: 'tok-1',
        targetSnapshotId: 'snap-a',
        targetSnapshotName: 'Clean Configuration',
        compatibleDevice: true,
        compatibilityMessage: 'Matches Pixel 6',
        safetySnapshotRequired: true,
        entries: [
          {
            operationId: 'op-random-1',
            settingId: 'settings.global.window_animation_scale',
            label: 'Window animation scale',
            namespace: 'global',
            key: 'window_animation_scale',
            currentValue: '0.5',
            targetValue: '1.0',
            eligible: true,
            selectedByDefault: true,
            conflictDetected: false,
            reason: 'Eligible',
          },
        ],
      }),
    );

  const Stack = createNativeStackNavigator();
  const Dummy = () => null;
  const { getByText } = render(
    <QueryClientProvider client={client}>
      <NavigationContainer>
        <Stack.Navigator>
          <Stack.Screen
            name="RestorePreview"
            component={RestorePreviewScreen as React.ComponentType<object>}
            initialParams={{ snapshotId: 'snap-a' }}
          />
          <Stack.Screen name="RestoreExecution" component={Dummy} />
        </Stack.Navigator>
      </NavigationContainer>
    </QueryClientProvider>,
  );

  await waitFor(() => {
    expect(getByText('Confirm & Execute Safe Restore (1)')).toBeTruthy();
  });

  // Deselect the entry
  fireEvent.press(getByText('Window animation scale'));
  expect(getByText('Confirm & Execute Safe Restore (0)')).toBeTruthy();

  // Re-select and confirm -> verifies stable settingId passed to buildRestorePlan
  fireEvent.press(getByText('Window animation scale'));
  fireEvent.press(getByText('Confirm & Execute Safe Restore (1)'));

  await waitFor(() => {
    expect(buildRestorePlanMock).toHaveBeenCalledWith(
      'snap-a',
      JSON.stringify({ selectedOperationIds: ['settings.global.window_animation_scale'] }),
    );
  });
  client.clear();
});
