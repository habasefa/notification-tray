# When the design does not show

Start with the log. The package says why it did not draw a layout:

```bash
adb logcat -s NotificationTray
```

## The standard title and text show

| Log                                          | Cause and fix                                                                        |
| -------------------------------------------- | ------------------------------------------------------------------------------------ |
| `no bundled image …`                         | The name is not in the plugin's `images`, or there was no new build after adding it. |
| `already expired`, `countdown already ended` | The time has passed, or it is in seconds. Use milliseconds.                          |
| `unknown node with keys …`                   | A misspelled block, or one that this build does not know.                            |
| `unsupported version …`                      | `v` must be `1`.                                                                     |
| `collapsed is missing`                       | Every layout needs `collapsed`.                                                      |
| `bad color …`                                | Colors are `#rrggbb` or `#aarrggbb`. `#fff` and `red` do not work.                   |
| `images need … bytes`                        | Use fewer or smaller images.                                                         |
| nothing                                      | See below.                                                                           |

Nothing in the log means that the package never got a layout:

1. **The build.** Is `traySpecVersion` `1` in the installed app? `0` means that it was built without the package, or is Expo Go.
2. **The payload.** The layout must be at `data.tray`, not at the top level of the push.
3. **Firebase directly.** The layout goes in `data.body`, as JSON text, as in [server.md](server.md).
4. **Another library.** Only one service of an app gets its pushes, and only one receiver the events of `expo-notifications`.
   Look in the merged `AndroidManifest.xml` for other packages with `com.google.firebase.MESSAGING_EVENT` or
   `expo.modules.notifications.NOTIFICATION_EVENT`, such as `@react-native-firebase/messaging`.
5. **Only scheduled notifications work.** Then the push is the problem: see 3 and 4. Always test with a real push and the
   app closed, because a scheduled notification takes another path.

## Nothing shows at all

This is not about the design. Check the same push without `data.tray`. If it does not arrive either, look at the permission,
the channel's importance, the error in the push service's response, and whether the app was force-stopped, which blocks
pushes until it is opened again. While the app is open, `setNotificationHandler` decides.

## It shows, but looks wrong

- **An icon and an arrow beside the design:** Android 12 and newer draw them for every app.
- **The background color is missing:** with `fullCard`, a light and dark pair gives way to the system's card.
- **Only titles show:** several notifications of one app are folded into a group. Open it, or test with a single one.
- **Text is cut off or pushed out:** add `flex: true` and `lines`, or shorten `collapsed` to 48dp.
- **Updates pile up instead of replacing each other:** the pushes have no `tag`, or different ones.
- **Every update makes a sound:** set `alertOnce: true` in the layout.
- **A progress bar is missing or tiny:** it sits in a `row` or in a column without `flex: true`, so it has no width.
- **An animation stands still:** animations are off in the phone's settings, or it has a `tint` before Android 12.
- **An image from a URL is missing:** it took over 6 seconds, is over 512 KB, or is not `https`.
