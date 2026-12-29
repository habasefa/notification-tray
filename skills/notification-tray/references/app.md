# Install it in the app

## 1. Packages

```bash
npx expo install @ajora/notification-tray expo-notifications
```

## 2. Images

Every image that a design refers to by name is bundled through the config plugin. In `app.json`:

```json
{
  "expo": {
    "plugins": [
      "expo-notifications",
      ["@ajora/notification-tray", { "images": { "tray_flame": "./assets/tray/flame.png" } }]
    ]
  }
}
```

With `app.config.ts` or `app.config.js`, add the same entry to the existing `plugins` array.

- Names use lowercase letters, digits and underscores, and start with a letter. Prefix them (`tray_`) so that they do not
  collide with other Android resources.
- Files are PNG, WebP or JPEG. 640 pixels on the longer side is enough for any phone.
- Use a transparent background, and check that the picture is readable on white and on black. A design can recolor an image with `tint`, which suits one-color logos.
- For an animation, give the name an object: `{ "frames": ["./assets/a-1.png", "./assets/a-2.png"], "interval": 150 }`. Use
  2 to 24 PNG or WebP files of the same size. 4 to 8 of about 400 pixels are plenty. While the tray is open, an
  animation takes 2 to 3 times the processor time of a still picture, so keep it for moments that matter. A push refers to it by its name, like any other image. GIF, Lottie, Rive and video files do
  not work, so export frames from them.
- Without bundled images, leave the options out: `"@ajora/notification-tray"`.

## 3. Permission and channel

Skip what the app already does. Android 13 and newer ask the user, and only after a channel exists:

```ts
import * as Notifications from 'expo-notifications';

await Notifications.setNotificationChannelAsync('reminders', {
  name: 'Reminders',
  importance: Notifications.AndroidImportance.HIGH,
});
const { granted } = await Notifications.requestPermissionsAsync();
```

Ask at a moment when the user understands why, not at the first launch.

## 4. Save the version with the token

```ts
import { traySpecVersion } from '@ajora/notification-tray';

await saveToken({ token, traySpecVersion });
```

`traySpecVersion` is the newest layout version the installed build draws, and `0` on iPhones and in Expo Go. Saving it is
optional: a design sent to a build without support shows the title and text.

## 5. Build

```bash
npx expo run:android
```

Or make a new EAS build. Projects with `runtimeVersion` set by hand need a new one, because the native code changed.
With the `fingerprint` policy that happens by itself.

## 6. Try one without a server

```ts
import { streakLayout } from '@ajora/notification-tray/layouts';

await Notifications.scheduleNotificationAsync({
  content: { title: 'Fallback title', body: 'Fallback text', data: { tray: layout } },
  trigger: {
    type: Notifications.SchedulableTriggerInputTypes.TIME_INTERVAL,
    seconds: 5,
    channelId: 'reminders',
  },
});
```

Close the app within the five seconds to see that the design does not need it. While the app is open, a notification shows
only if `Notifications.setNotificationHandler` returns `shouldShowBanner` and `shouldShowList`.

Taps and buttons are those of `expo-notifications`: `addNotificationResponseReceivedListener`, and `categoryIdentifier` for
buttons. Keep the project's code for them as it is.
