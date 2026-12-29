# Design a layout

```ts
import type { TrayLayout } from '@ajora/notification-tray/layouts';

const layout: TrayLayout = {
  v: 1, // always 1
  fullCard: true, // directly on the notification's card
  collapsed: {}, // one block, up to 48dp high
  expanded: {}, // optional, one block, up to 252dp high
};
```

## Start from a ready design

Pick by what the notification is for. Write a layout only if none fits. All are exported from
`@ajora/notification-tray/layouts`, and their types say what they take.

| For                                   | Function          | Needs, besides `title`, `body` and `colors`                          |
| ------------------------------------- | ----------------- | -------------------------------------------------------------------- |
| Streaks and habits                    | `streakLayout`    | `countdownLabel`, `endsAt`, `week`, `weekLabels`, `weekDescription`  |
| Exams, events, offers, plans that end | `countdownLayout` | `countdownLabel`, `endsAt`                                           |
| Goals, courses, orders on their way   | `progressLayout`  | `value`, `max` (100). Send again with the same `tag` to move the bar |
| Levels, badges, wins                  | `rewardLayout`    | nothing                                                              |

`image` and `logo` are optional. `colors` always has `card` and `ink`; `streakLayout` adds `accent` and
`countdown`, `countdownLayout` adds `countdown`, and `progressLayout` adds `accent`.

For chat messages and news, recommend the standard notification: it has replies and people's pictures. For a ride or
delivery on Android 16, tell the user about the system's Live Updates, which do not take a custom layout.

## What can be changed

| Change                                                                 | Takes                               |
| ---------------------------------------------------------------------- | ----------------------------------- |
| Text, colors, sizes, order, the design, which bundled picture          | The next push                       |
| New bundled pictures or animation frames                               | A new build                         |
| Fonts, shadows, other gradients than those of `fill`, exact positions  | Not possible. Put them in a picture |
| HTML, CSS, React components, videos, sliders, a second line of buttons | Not possible                        |
| The system's card, app icon and arrow on Android 12 and newer          | Not possible for any app            |

## Blocks

| Block                     | Options (default)                                                                                                     |
| ------------------------- | --------------------------------------------------------------------------------------------------------------------- |
| `{ row: [...] }`          | `flex`, `background`, `fill`, `padding` up to 32, or `[horizontal, vertical]`                                         |
| `{ column: [...] }`       | same as `row`                                                                                                         |
| `{ text: '...' }`         | `size` 8 to 40 (14), `color`, `bold`, `lines` 1 to 6 (1), `flex`                                                      |
| `{ image: 'tray_flame' }` | `size` 8 to 160 (40), `label`, `tint`. Or an `https://` URL                                                           |
| `{ countdown: ms }`       | `size` (14), `color`                                                                                                  |
| `{ progress: 80 }`        | `max` (100), `color`. As wide as its column, so in a `row` put it in a column with `flex: true`                       |
| `{ dots: [1, 2, 0] }`     | `color` (required), `labels`, `labelColor`, `size` 8 to 40 (26), `label`. 1 to 14 circles; 0 empty, 1 done, 2 current |
| `{ space: 8 }`            | up to 64                                                                                                              |

A layout has at most 40 blocks, 6 levels deep. An unknown block means the standard notification.

## Rules for a design that works

- **Give `collapsed` two short lines at most.** It is what most people see. Put the one thing that matters there.
- **Keep a picture in `collapsed` smaller than 48dp minus twice the vertical padding.** If it does not fit, all text shrinks to
  60% and the picture is still cut off.
- **Put `flex: true` on the text or column that should take the free width.** Without it, long text pushes what follows
  out of the card. Use it on blocks inside a `row`.
- **Use `[light, dark]` colors for all text.** Without `color`, text gets the system's color, which is also readable in both.
- **`background` and `fullCard`:** on Android 12 and newer a light and dark pair is left out, because the system's card
  already is one. A strong single color stays as a card inside the card. For that look, leave `fullCard` out.
- **If the user wants a card in a strong color, use `fill: 'spotlight'`:** the color is lit up behind a picture at the end and deeper toward the
  start, where the text is. Give one vivid color that white text can be read on, put the picture last in the row, and make the
  title large (24) when expanded. `frame` is a thin line, a gap, then the flat color (leave 5dp of padding for it). `glow` and
  `fade` let the system's card through, so their text needs a `[light, dark]` pair. `solid`, the default, looks like a sticker.
- **Leave `background` out unless the user asks for a color.** Without it the design sits on the system's card, as the ready
  designs do, and suits both themes.
- **Do not add a logo by default.** The phone already shows the app's icon beside the design. That icon and its color are
  `icon` and `color` of the `expo-notifications` plugin.
- **Give pictures with meaning a `label`,** and leave it out for decoration. Always give `dots` one, such as
  "5 of 7 days done".
- **Use one animation at most,** for the thing that matters. It is an `image` whose name has `frames` in the config plugin, as
  in [app.md](app.md). The first frame has to work on its own: people who turned animations off see only that one, and so do
  phones before Android 12 if it has a `tint`.
- **Bundle images that you use often.** One from a URL is left out if it takes over 6 seconds or 512 KB.
- **Leave room for translations** with `lines: 2`. Rows and circles turn around by themselves in right-to-left languages.
- Large font settings make text smaller until it fits, so do not fill the whole height.

## Examples

A delivery with a clock and progress:

```json
{
  "v": 1,
  "fullCard": true,
  "collapsed": {
    "row": [
      { "image": "tray_scooter", "size": 40 },
      { "space": 10 },
      { "text": "Almost there", "bold": true, "flex": true },
      { "countdown": 1893456000000, "size": 16 }
    ]
  },
  "expanded": {
    "column": [
      { "text": "Almost there", "bold": true, "size": 18 },
      { "text": "Sara is two streets away.", "lines": 2 },
      { "space": 10 },
      { "progress": 80, "color": "#16a34a" }
    ]
  }
}
```

A card in a brand color:

```json
{
  "v": 1,
  "collapsed": {
    "row": [
      {
        "column": [
          { "text": "Level 7", "bold": true, "color": "#ffffff" },
          { "text": "320 of 500 points", "size": 12, "color": "#ffffff" }
        ],
        "flex": true
      },
      { "image": "tray_flame", "size": 34 }
    ],
    "background": "#7440ff",
    "fill": "spotlight",
    "padding": [14, 6]
  }
}
```

Check every layout with `scripts/check-layout.mjs`, then look at it on a device.
