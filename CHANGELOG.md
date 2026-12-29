# Changelog

## 0.1.0

First release.

- Layouts sent in a push and drawn natively on Android, without starting JavaScript.
- Rows, columns, text, images, live countdowns, progress bars and rows of circles.
- An optional `background` in your own color, with `fill` for a spotlight, a frame, a glow or a fade.
- Animations from picture frames, which play only while the notification is on screen.
- `fullCard`, which puts the design directly on the notification's card. Up to Android 11 the design is the card.
- Every layout that cannot be drawn falls back to the standard notification.
- Four ready designs: `streakLayout`, `countdownLayout`, `progressLayout` and `rewardLayout`.
- A push with the `tag` of one that is showing replaces it, with the app open or closed. `alertOnce` keeps it quiet.
- A config plugin that bundles images.
- An agent skill for Claude Code, Codex, OpenCode and others, with a script that checks layouts.
