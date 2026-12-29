import { traySpecVersion } from '../index';

it('is 0 where the native part is missing, such as Expo Go', () => {
  expect(traySpecVersion).toBe(0);
});
