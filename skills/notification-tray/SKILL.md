---
name: notification-tray
description: Adds custom Android notification designs to an Expo or React Native app with @ajora/notification-tray and expo-notifications. Covers installing it, sending a design in a push from Node.js, Python or Firebase, writing and checking layouts, and finding out why the standard notification shows. Use for streak reminders, exam or offer countdowns, progress that updates in place, rewards, images or branded layouts in notifications, or when code mentions data.tray, TrayLayout, streakLayout, countdownLayout, progressLayout, rewardLayout or traySpecVersion.
license: MIT
compatibility: Expo SDK 58 or newer with a development or production build. Designs show on Android only.
---

# Notification tray

A push carries a small JSON layout in `data.tray`. The phone draws it natively, even while the app is closed. If a layout
cannot be drawn, the standard title and text show.

## Pick the part you need

Read only the reference for the task. A full integration goes through them in this order.

| Task                                                                                  | Read                                                           |
| ------------------------------------------------------------------------------------- | -------------------------------------------------------------- |
| Install the package, bundle images and animations, ask for permission                 | [references/app.md](references/app.md)                         |
| Send a design from a server, update one that is showing, or schedule one on the phone | [references/server.md](references/server.md)                   |
| Choose a ready design, or create or change one                                        | [references/design.md](references/design.md)                   |
| The standard notification shows, or nothing does                                      | [references/troubleshooting.md](references/troubleshooting.md) |

## Before you start

1. Find the app's `package.json` and `app.json` or `app.config.*`. Check that Expo is 58 or newer. If it is older, stop and
   say so: upgrading the SDK is the user's decision.
2. See how the project sends notifications today: search for `expo-notifications`, `exp.host`, `firebase` and `fcm`. Add
   `data.tray` to that code. Do not build a second way of sending.
3. The app and the server are often separate repositories. Say which part you did if you can only reach one.

## Rules that are easy to break

- **Always send `title` and `body` too.** iPhones, older builds and failed layouts show those.
- **A new build is needed** after installing the package or changing its images. An over-the-air update or a reload is not
  enough, and Expo Go never shows designs.
- **Never edit `android/` by hand** in a project that uses prebuild. The config plugin writes what is needed.
- **An update needs the same `tag`** as the push it replaces, and `alertOnce` to stay quiet.
- **Times are milliseconds** since the epoch. Python's `time.time()` is seconds.
- **The whole push must stay under 4,096 bytes.** Amharic, Arabic, Hindi and similar scripts take 2 or 3 bytes a letter.
- **Since Android 12 the system draws the card, the app's icon and the arrow.** No setting removes them. Do not promise
  the user a design without them.

## Check your work

Write the layout your code produces to a file and check it with the script in this skill's folder:

```bash
node scripts/check-layout.mjs layout.json --images tray_flame,tray_logo
```

It needs no packages, and finds what the phone would refuse. It cannot see how a design looks. For that, show it on an
Android device or emulator with a new build, closed and opened, in light and dark. If you cannot run one, tell the user that
the look is unchecked. If the design comes in a push, also send a real one with the app closed: a scheduled notification takes
another path.
