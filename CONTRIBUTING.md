# Contributing

Bug reports, designs, tests and code are welcome. By taking part you agree to the [Code of Conduct](CODE_OF_CONDUCT.md).

## Set up

You need Node.js 22, JDK 17 and the Android SDK.

```bash
git clone https://github.com/habasefa/notification-tray.git
cd notification-tray
npm install
cd example && npm install
npx expo run:android
```

The example app uses the package's source from the folder above it.

## Where things are

| Folder             | What                                                                                                |
| ------------------ | --------------------------------------------------------------------------------------------------- |
| `src`              | The layout types and ready-made layouts. `layouts.ts` is the part for servers.                      |
| `android/src/main` | Takes a push (`TrayMessagingService`), reads its layout (`TraySpec`) and draws it (`TrayRenderer`). |
| `plugin`           | The config plugin that bundles images.                                                              |
| `example`          | An app for trying designs.                                                                          |
| `skills`           | The skill for coding agents, and the layout checker.                                                |

## Check a change

```bash
npm run typecheck && npm run lint && npm test
```

The Android tests need the example's native project (`npx expo prebuild --platform android` in `example`) and a device or
emulator. Run them in `example/android`:

```bash
./gradlew :ajora-notification-tray:testDebugUnitTest
./gradlew :ajora-notification-tray:connectedDebugAndroidTest
```

If you change a ready design, run `npm run prepare && npm run fixture` to update the layouts that the Android tests draw.

The limits are in three places that have to agree: `TraySpec.kt`, the comments in `src/types.ts`, and
`skills/notification-tray/scripts/check-layout.mjs`.

A new block or option has to be ignored or refused safely by builds that do not know it yet. Those show the standard
notification, so raise `TraySpec.VERSION` only if an existing layout would mean something else.

RemoteViews fail silently: the system drops a notification it cannot draw. Try a drawing change on the oldest and the
newest Android version you can.
