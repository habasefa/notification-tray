# Send a design

Put the layout in `data.tray` of the push that the project already sends. Keep its other `data` keys, `channelId` and
`categoryId`.

## Expo's push service, Node.js

`@ajora/notification-tray/layouts` has no native code and runs on a server. It has the types and four ready designs, listed
in [design.md](design.md).

```ts
import { streakLayout } from '@ajora/notification-tray/layouts';

const layout = streakLayout({
  title: '12-day streak 🔥',
  body: 'One short lesson today keeps it alive.',
  countdownLabel: 'Ends in',
  endsAt: endOfDay.getTime(), // milliseconds
  week: [1, 1, 1, 1, 1, 2, 0], // 0 empty, 1 done, 2 today
  weekLabels: ['M', 'T', 'W', 'T', 'F', 'S', 'S'],
  weekDescription: '5 of 7 days done this week',
  image: 'tray_flame',
  colors: {
    card: ['#ffffff', '#000000'],
    ink: ['#19191b', '#ffffff'],
    accent: '#ffc529',
    countdown: ['#c2410c', '#fb923c'],
  },
});

await fetch('https://exp.host/--/api/v2/push/send', {
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({
    to: token,
    title: '12-day streak 🔥',
    body: 'One short lesson today keeps it alive.',
    channelId: 'reminders',
    priority: 'high',
    data: { tray: layout },
  }),
});
```

`endsAt` is the end of the day where the person lives, not where the server runs.

## Expo's push service, Python and other languages

A layout is plain JSON, so build it as a dictionary. Times must be whole milliseconds.

```python
ends_at = int(end_of_day.timestamp() * 1000)

layout = {
    "v": 1,
    "fullCard": True,
    "collapsed": {
        "row": [
            {"text": "12-day streak 🔥", "bold": True, "flex": True},
            {"countdown": ends_at, "color": ["#c2410c", "#fb923c"]},
        ]
    },
}

requests.post(
    "https://exp.host/--/api/v2/push/send",
    json={
        "to": token,
        "title": "12-day streak 🔥",
        "body": "One short lesson today keeps it alive.",
        "channelId": "reminders",
        "priority": "high",
        "data": {"tray": layout},
    },
    timeout=10,
)
```

Read the response. `DeviceNotRegistered` means that the token should be deleted, `MessageTooBig` that the push is over
4,096 bytes, and `InvalidCredentials` that the project has no Firebase key for this app on Expo.

## Firebase directly

Send the usual message, with the data in `body` as JSON text, which is where `expo-notifications` reads it. The same message
works for iPhones and older builds, which show the title and text:

```ts
await getMessaging().send({
  token,
  notification: { title: '12-day streak 🔥', body: 'One short lesson today keeps it alive.' },
  android: { priority: 'high', notification: { channelId: 'reminders' } },
  data: { body: JSON.stringify({ tray: layout }) },
});
```

A data-only message works too, with the text in `data.title` and `data.message` and the channel in `data.channelId`. Data at
the top level of `data`, outside `body`, does not reach the design.

## Update one that is already showing

Send the next push with the same `tag`. It replaces the one that is showing, with the app open or closed:

```ts
import { progressLayout } from '@ajora/notification-tray/layouts';

const push = {
  to: token,
  title: '4 of 5 lessons today',
  body: 'One more to reach your goal.',
  channelId: 'goals',
  priority: 'high',
  tag: `goal-${day}`, // the same for every update
  data: { tray: progressLayout({ title, body, value: 4, max: 5, colors }) },
};
```

- `alertOnce: true` in the layout keeps updates quiet. `progressLayout` sets it. Without it every update makes a sound.
- Directly through Firebase, use `android: { notification: { tag } }`.
- Use one `tag` for each thing that is tracked, such as an order's id. One `tag` for everything makes unrelated
  notifications replace each other.
- Send when something happened, not on a timer. A `countdown` runs by itself.
- `tag` is for Android. On iPhones, `collapseId` does the same.

## Scheduled on the phone

`Notifications.scheduleNotificationAsync` takes the same layout in `content.data.tray`. Its times are fixed when it is
scheduled, so a daily repeating notification must not contain a countdown.

## Good to know

- `expiresAt` removes the notification at that moment, on Android 8 and newer. By default that is when its last countdown ends.
- A push that arrives after `expiresAt` shows the standard notification.
- Keep the layout under about 2,000 bytes to leave room for the rest of the push.
- Text from users is drawn as it is. It is never run, and is cut off after 500 characters.
