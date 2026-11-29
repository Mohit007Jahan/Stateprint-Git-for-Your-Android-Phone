import { DeviceEventEmitter } from 'react-native';
import type {
  CaptureProgressEvent,
  RestoreProgressEvent,
  ShizukuStatus,
} from '../types/stateprint';

export type NativeEventName =
  | 'ShizukuStatusChanged'
  | 'PrivilegedServiceConnected'
  | 'PrivilegedServiceDisconnected'
  | 'CaptureProgress'
  | 'RestoreProgress'
  | 'RestoreOperationCompleted'
  | 'RestoreInterrupted';

export function subscribeNativeEvent<T>(
  eventName: NativeEventName,
  listener: (payload: T) => void,
): () => void {
  const sub = DeviceEventEmitter.addListener(eventName, (raw: unknown) => {
    if (typeof raw === 'string') {
      try {
        listener(JSON.parse(raw) as T);
      } catch {
        // Ignore malformed event payloads rather than crashing UI.
      }
    } else if (typeof raw === 'object' && raw !== null) {
      listener(raw as T);
    }
  });
  return () => {
    sub.remove();
  };
}

export function subscribeShizukuStatus(
  listener: (status: ShizukuStatus) => void,
): () => void {
  return subscribeNativeEvent<ShizukuStatus>('ShizukuStatusChanged', listener);
}

export function subscribeCaptureProgress(
  listener: (progress: CaptureProgressEvent) => void,
): () => void {
  return subscribeNativeEvent<CaptureProgressEvent>('CaptureProgress', listener);
}

export function subscribeRestoreProgress(
  listener: (progress: RestoreProgressEvent) => void,
): () => void {
  return subscribeNativeEvent<RestoreProgressEvent>('RestoreProgress', listener);
}
