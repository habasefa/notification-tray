import { requireOptionalNativeModule } from 'expo';

export * from './layouts.ts';

/**
 * The newest layout version this build draws, or 0 if it draws none, as on iOS
 * and in Expo Go. Store it with the push token to know who can get a layout.
 */
export const traySpecVersion: number =
  requireOptionalNativeModule<{ specVersion: number }>('AjoraNotificationTray')?.specVersion ?? 0;
