<h1 align="center">@ajora/notification-tray</h1>

<p align="center">
  <b>Your own notification designs for Expo apps.</b><br>
  Sent in a push, drawn natively, with the app closed.
</p>

<p align="center">
  <a href="https://www.npmjs.com/package/@ajora/notification-tray"><img alt="npm" src="https://img.shields.io/npm/v/@ajora/notification-tray.svg"></a>
  <a href="https://github.com/habasefa/notification-tray/actions/workflows/ci.yml"><img alt="CI" src="https://github.com/habasefa/notification-tray/actions/workflows/ci.yml/badge.svg"></a>
  <a href="LICENSE"><img alt="License: MIT" src="https://img.shields.io/badge/license-MIT-blue.svg"></a>
</p>

![Four designs on Android 17, in light and dark: a streak reminder, a new level, an exam countdown and a progress bar](media/designs.png)

<p align="center"><i>The four ready designs on Android 17, in light and dark.</i></p>

A push normally shows a title and a line of text. With this package it can also carry a small JSON layout, which the phone
draws with Android's own views. JavaScript does not have to start, and a new design needs no app update: change it on
your server, and the next push has it.

- **Made of blocks:** text, images, live countdowns, progress bars and rows of circles, in rows and columns
- **Animated:** pictures that move while the notification is on screen
- **Light and dark** colors that follow the phone, even while the notification is showing
- **Never a missing notification:** if a layout cannot be drawn, people see the standard title and text
- **On top of [`expo-notifications`](https://docs.expo.dev/versions/latest/sdk/notifications/):** taps, buttons, channels and scheduling work as before
- **Ready for coding agents:** [one skill](#let-your-coding-agent-do-it) for Claude Code, Codex, OpenCode, Cursor and others

**Contents:** [What it is good for](#what-it-is-good-for) · [Quick start](#quick-start) · [Coding agents](#let-your-coding-agent-do-it) · [Sending](#send-it-from-your-server) ·
[Updating](#update-one-that-is-already-showing) · [Customizing](#customize-it) · [What Android decides](#what-android-decides) · [Troubleshooting](#troubleshooting)

## What it is good for

People should understand it without opening the app. Four designs are ready to use, each a function that returns a layout:

| Use it for                               | Function          | Shows                                                   |
| ---------------------------------------- | ----------------- | ------------------------------------------------------- |
| Streaks and habits                       | `streakLayout`    | Picture, live clock, the week as circles                |
| Exams, events, offers and plans that end | `countdownLayout` | Picture, live clock                                     |
| Goals, courses, orders on their way      | `progressLayout`  | Picture, a bar that you can move with a push            |
| Levels, badges, wins                     | `rewardLayout`    | Large title and picture, for a moment worth celebrating |
| Anything else                            | A layout of yours | [Rows, columns and blocks](#customize-it)               |

It is a poor fit for chat messages and news, which are mostly text: the standard notification has replies and people's
pictures. It is also not a [Live Update](https://developer.android.com/develop/ui/views/notifications/live-update), which
Android 16 pins for a ride or a delivery and which cannot have a custom layout.

## Works with

|                               | Shows                                                       |
| ----------------------------- | ----------------------------------------------------------- |
| Android 12 and newer          | Your design, on the notification card that the system draws |
| Android 7 to 11               | The same, or [as the whole card](#what-android-decides)     |
| iPhone, Expo Go, older builds | The standard title and text                                 |

You need Expo SDK 58 or newer, and a development or production build.

## Quick start

**1. Install**

```bash
npx expo install @ajora/notification-tray expo-notifications
```

**2. Add your images** to `app.json`. Each gets a name that a push can refer to:

```json
{
  "expo": {
    "plugins": [
      "expo-notifications",
      [
        "@ajora/notification-tray",
        { "images": { "tray_flame": "./assets/flame.png" } }
      ]
    ]
  }
}
```

**3. Build the app again.** The package has native code, so a reload or an over-the-air update is not enough.

```bash
npx expo run:android
```

**4. Show a design.** No server is needed to try one:

```ts
import { streakLayout } from '@ajora/notification-tray';
import * as Notifications from 'expo-notifications';

await Notifications.setNotificationChannelAsync('reminders', {
  name: 'Reminders',
  importance: Notifications.AndroidImportance.HIGH,
});
await Notifications.requestPermissionsAsync();

const title = '12-day streak 🔥';
const body = 'One short lesson today keeps it alive.';

await Notifications.scheduleNotificationAsync({
  content: {
    title, // what other phones show
    body,
    data: {
      tray: streakLayout({
        title,
        body,
        countdownLabel: 'Ends in',
        endsAt: Date.now() + 4 * 60 * 60 * 1000,
        week: [1, 1, 1, 1, 1, 2, 0], // 0 empty, 1 done, 2 today
        weekLabels: ['M', 'T', 'W', 'T', 'F', 'S', 'S'],
        weekDescription: '5 of 7 days done this week',
        image: 'tray_flame',
        colors: {
          card: ['#ffffff', '#000000'], // light, dark
          ink: ['#19191b', '#ffffff'],
          accent: '#ffc529',
          countdown: ['#c2410c', '#fb923c'],
        },
      }),
    },
  },
  trigger: {
    type: Notifications.SchedulableTriggerInputTypes.TIME_INTERVAL,
    seconds: 5,
    channelId: 'reminders',
  },
});
```

Close the app within the five seconds. The design shows without it.

## Let your coding agent do it

This repository has an [agent skill](skills/notification-tray/SKILL.md). It teaches your agent to install the package, send
designs from your server, write new ones, check them, and find out why one does not show.

| Agent                                  | Install                                                                      |
| -------------------------------------- | ---------------------------------------------------------------------------- |
| Claude Code                            | `/plugin install notification-tray --marketplace habasefa/notification-tray` |
| Codex                                  | `npx skills@latest add habasefa/notification-tray -a codex`                  |
| OpenCode                               | `npx skills@latest add habasefa/notification-tray -a opencode`               |
| Cursor, Copilot, Gemini CLI and others | `npx skills@latest add habasefa/notification-tray`                           |

The npm package contains the same skill. With `npx skills@latest sync` your agent gets the one that matches the version you
installed. The installer needs Node.js 22.20 or newer.

Then ask for what you want:

> Add a streak reminder with a live countdown to our evening push.

> Design an order notification with a progress bar in our brand color.

> Our design shows on my phone but not on my colleague's. Find out why.

## Send it from your server

Put the layout in `data.tray` of the push, next to the title and body.

```ts
await fetch('https://exp.host/--/api/v2/push/send', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({
    to: token,
    title: '12-day streak 🔥',
    body: 'One short lesson today keeps it alive.',
    channelId: 'reminders',
    priority: 'high',
    data: { tray: layout }, // from streakLayout({ ... }) or your own
  }),
});
```

On a server, import the ready designs and the types from `@ajora/notification-tray/layouts`. It has no native code and runs in
Node.js 18 and newer.

<details>
<summary><b>Python, or any other language</b></summary>

<br>

A layout is plain JSON. Times are whole **milliseconds**, and Python's are seconds.

```python
requests.post(
    "https://exp.host/--/api/v2/push/send",
    json={
        "to": token,
        "title": "Your order is on its way",
        "body": "Sara is two streets away.",
        "channelId": "orders",
        "priority": "high",
        "data": {
            "tray": {
                "v": 1,
                "fullCard": True,
                "collapsed": {
                    "row": [
                        {"text": "Almost there", "bold": True, "flex": True},
                        {"countdown": int(arrives_at.timestamp() * 1000)},
                    ]
                },
            }
        },
    },
    timeout=10,
)
```

</details>

<details>
<summary><b>Firebase, without Expo's push service</b></summary>

<br>

`expo-notifications` reads its data from `body`, as JSON text:

```ts
await getMessaging().send({
  token,
  notification: { title: 'Your order is on its way', body: 'Sara is two streets away.' },
  android: { priority: 'high', notification: { channelId: 'orders' } },
  data: { body: JSON.stringify({ tray: layout }) },
});
```

</details>

<details>
<summary><b>Know which phones can draw a design</b></summary>

<br>

`traySpecVersion` is the newest layout version that the installed build can draw, or `0` for none. Save it with the push token:

```ts
import { traySpecVersion } from '@ajora/notification-tray';

await saveToken({ token, traySpecVersion });
```

This is optional. A build without support shows the title and text.

</details>

## Update one that is already showing

Give the push a `tag`. The next push with the same `tag` takes the place of the first, also while the app is closed:

```ts
import { progressLayout } from '@ajora/notification-tray/layouts';

const title = '4 of 5 lessons today';
const body = 'One more to reach your goal.';

const push = {
  to: token,
  title,
  body,
  channelId: 'goals',
  priority: 'high',
  tag: 'daily-goal', // the same for every update
  data: { tray: progressLayout({ title, body, value: 4, max: 5, image: 'tray_target', colors }) },
};
```

`progressLayout` sets `alertOnce`, so only the first one makes a sound. Set it on your own layouts for the same. Directly
through Firebase, `tag` goes in `android.notification`.

- Every change is a push. Send one when something happened, not on a timer: Android skips updates that come too fast, and
  Firebase [limits](https://firebase.google.com/docs/cloud-messaging/throttling-and-quotas) pushes to one phone, most of all
  those with a `collapseId` (20 at once, then one every 3 minutes). A `countdown` runs by itself and needs none.
- If the person swiped the first one away, the next push shows as a new notification, with a sound.

## Customize it

A design is JSON, not HTML or React Native: Android does not allow either in the tray. This is what you can change, and what
it takes:

| Change                                                                | Takes                                             |
| --------------------------------------------------------------------- | ------------------------------------------------- |
| Text, language, colors, sizes, order, which design                    | Nothing. The next push has it                     |
| Which bundled picture or animation shows, or one from a URL           | Nothing. The next push has it                     |
| New bundled pictures or animation frames                              | A new build of the app                            |
| Fonts, shadows, other gradients than those of `fill`, exact positions | Not possible. Put them in a picture               |
| The system's card, app icon and arrow on Android 12 and newer         | Not possible for [any app](#what-android-decides) |

The ready designs take your texts, pictures and `colors`. `image` and `logo` can be left out. To change more, write the layout:

```ts
import type { TrayLayout } from '@ajora/notification-tray/layouts';

const delivery: TrayLayout = {
  v: 1,
  fullCard: true,
  collapsed: {
    row: [
      { image: 'tray_scooter', size: 40 },
      { space: 10 },
      { text: 'Almost there', bold: true, flex: true },
      { countdown: arrivesAt, size: 16 },
    ],
  },
  expanded: {
    column: [
      { text: 'Almost there', bold: true, size: 18 },
      { text: 'Sara is two streets away.' },
      { space: 10 },
      { progress: 80, color: '#16a34a' },
    ],
  },
};
```

| Block       | Shows                                         | Options                                          |
| ----------- | --------------------------------------------- | ------------------------------------------------ |
| `row`       | Its blocks side by side                       | `flex`, `background`, `fill`, `padding`          |
| `column`    | Its blocks below each other                   | `flex`, `background`, `fill`, `padding`          |
| `text`      | Text, cut off after `lines`                   | `size`, `color`, `bold`, `lines`, `flex`         |
| `image`     | A bundled image or animation, or an https URL | `size`, `label`, `tint`                          |
| `countdown` | A clock that runs to a moment                 | `size`, `color`                                  |
| `progress`  | A progress bar                                | `max`, `color`                                   |
| `dots`      | A row of circles, such as days                | `labels`, `size`, `color`, `labelColor`, `label` |
| `space`     | An empty gap in dp                            |                                                  |

`flex` takes the width that is left in a row. Colors are `#rrggbb`, `#aarrggbb`, or a `[light, dark]` pair. The
[design guide](skills/notification-tray/references/design.md) has every range and default, and more examples.

### Your own background color

The ready designs sit directly on the notification's card, which suits both themes. In your own layout, `background` puts a block on a color, and `fill` says how the color is spread:

| `fill`      | Looks like                                                                 | Text on it             |
| ----------- | -------------------------------------------------------------------------- | ---------------------- |
| `spotlight` | Your color lit up behind a picture at the end, and deeper toward the start | White                  |
| `frame`     | A thin line, a gap, then the color                                         | White                  |
| `glow`      | Color at the edges, clear in the middle                                    | A `[light, dark]` pair |
| `fade`      | Clear at the start, strong at the end                                      | A `[light, dark]` pair |
| `solid`     | The color everywhere. This is the default                                  | White                  |

```ts
{ row: [...], background: '#7440ff', fill: 'spotlight', padding: [18, 14] }
```

- You give one color. The shades, the light and the edge are made from it on the phone, so there is no picture to export.
- Choose a color that white text can be read on, such as `#7440ff`, or use dark text on a light color.
- `frame` needs 5dp of the padding for its line and gap.
- Before Android 12, `glow` and `fade` are an even, light wash of the color, and the others are `solid`.

### The app's own icon

The round icon beside the design is not part of it. Its picture and color are the `icon` and `color` of the
`expo-notifications` plugin, and changing them takes a new build. The picture has to be white on transparent. Since the phone
already shows it, leave `logo` out of a design unless you want your logo twice.

### Pictures

|                          | Still                                 | Animation frames              |
| ------------------------ | ------------------------------------- | ----------------------------- |
| WebP                     | Yes                                   | Yes, and usually the smallest |
| PNG                      | Yes                                   | Yes                           |
| JPEG                     | Yes, without a transparent background | No                            |
| `https://` URL           | Yes, up to 512 KB                     | No                            |
| SVG                      | Export it as PNG or WebP              | Export it as PNG or WebP      |
| GIF, Lottie, video, Rive | Export one frame                      | Export 4 to 8 frames          |

Use a transparent background, and check that the picture is readable on white and on black.

### Animations

Give an image several frames in `app.json`. A push uses it by its name, like any other image:

```json
{
  "images": {
    "tray_logo": "./assets/logo.png",
    "tray_flame": {
      "frames": ["./assets/flame-1.png", "./assets/flame-2.png", "./assets/flame-3.png"],
      "interval": 150
    }
  }
}
```

It repeats for as long as the notification is on screen, and does nothing while the tray is closed. 4 to 8 frames of about
400 pixels are plenty. New frames need a new build, and people who turned animations off see the first one. Keep animation
for the moments that matter: it stops being special when every notification moves.

**Check a layout before you send it.** The checker finds what a phone would refuse, and needs no packages:

```bash
node node_modules/@ajora/notification-tray/skills/notification-tray/scripts/check-layout.mjs layout.json
```

**Limits:** 40 blocks, 6 levels deep, and 4,096 bytes for the whole push.

## How it works

1. Firebase normally shows a push by itself while the app is closed. This package hands a push with a layout to
   `expo-notifications` instead, which builds the standard notification with its taps, buttons and channel.
2. This package reads `data.tray` and draws it with `RemoteViews`, the views that Android allows in the tray.
3. If anything is wrong with the layout, the notification from step 1 is shown as it is.

A layout is data. Nothing in it is run. The app loads images only from itself or over https, and limits their size.

Measured on a Samsung Galaxy with Android 14:

|                                                  | Still picture | Animation, 150 ms a frame |
| ------------------------------------------------ | ------------- | ------------------------- |
| Drawing the streak reminder, off the main thread | about 50 ms   | about 41 ms               |
| The first one after the app starts               | 49 to 75 ms   | 93 to 98 ms               |
| Processor while the tray is open, of one core    | 8 to 10%      | 19 to 24%                 |

A push to a closed app spent about 60 ms on an animated design, while the standard notification was being made.

With the tray closed, an animation costs nothing worth measuring. A slower one saves little: 400 ms a frame still took 14 to
18%.

## What Android decides

- **The card.** Since Android 12 the system draws the card, the app's icon and the arrow of every notification, and an app
  cannot replace them. With `fullCard` your design sits directly on that card. Up to Android 11 it _is_ the card, unless
  the notification has buttons, which Android would otherwise drop. Without `fullCard` your design is a card of its own
  inside the notification.
- **The background.** With `fullCard` on Android 12 and newer, an outer `background` that is a light and dark pair is left
  out, because the system's card already is one. A single strong color stays, as its text would be unreadable without it.
- **The height.** 48dp for `collapsed`, 252dp for `expanded`. With a large font setting, text gets smaller until it fits.
- **Several at once.** Android folds notifications of one app into a group that shows only their titles until it is opened.
- **The end.** A notification with a countdown is removed when it ends, on Android 8 and newer. Set `expiresAt` for another moment.

## Troubleshooting

If you see the standard notification, the device's log says why:

```bash
adb logcat -s NotificationTray
```

| Log                  | Meaning                                                                                  |
| -------------------- | ---------------------------------------------------------------------------------------- |
| `no bundled image …` | The name is not in the plugin's `images`, or the app was not built again after adding it |
| `already expired`    | The push arrived after `expiresAt`, or a time is in seconds instead of milliseconds      |
| `unknown node …`     | A misspelled block                                                                       |
| Nothing              | The layout is not at `data.tray`, or the build is without the package                    |

More causes are in the [troubleshooting guide](skills/notification-tray/references/troubleshooting.md).

## Contributing

Bug reports, designs and code are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) explains the setup, and the
[example app](example) has designs to start from. Report vulnerabilities as described in [SECURITY.md](SECURITY.md).

## License

[MIT](LICENSE)
