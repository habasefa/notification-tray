// Writes the layouts that the Android tests draw. Run `npm run build` first.
import { writeFileSync } from 'node:fs';

import { countdownLayout, progressLayout, rewardLayout, streakLayout } from '../build/layouts.js';

const endsAt = 1_000_000_000_000;
const colors = {
  card: ['#ffffff', '#000000'],
  ink: ['#19191b', '#ffffff'],
  accent: '#ffc529',
  countdown: ['#c2410c', '#fb923c'],
};

const designs = {
  streak: streakLayout({
    title: '12-day streak 🔥',
    body: 'One short lesson today keeps it alive.',
    countdownLabel: 'Ends in',
    endsAt,
    week: [1, 1, 1, 1, 1, 2, 0],
    weekLabels: ['M', 'T', 'W', 'T', 'F', 'S', 'S'],
    weekDescription: '5 of 7 days done this week',
    image: 'tray_flame',
    colors,
  }),
  countdown: countdownLayout({
    title: 'Biology mock exam',
    body: '60 questions, 2 hours. Have paper and a pen ready.',
    countdownLabel: 'Starts in',
    endsAt,
    image: 'tray_flame',
    colors,
  }),
  progress: progressLayout({
    title: '320 of 500 points',
    body: 'Two more lessons and you reach level 8.',
    value: 320,
    max: 500,
    image: 'tray_flame',
    colors,
  }),
  reward: rewardLayout({
    title: 'Level 7!',
    body: 'You are among the first 100 to get here this week.',
    image: 'tray_blaze',
    colors,
  }),
};

const assets = new URL('../android/src/androidTest/assets/', import.meta.url);
for (const [name, layout] of Object.entries(designs)) {
  writeFileSync(new URL(`${name}.json`, assets), JSON.stringify(layout, null, 2) + '\n');
}
