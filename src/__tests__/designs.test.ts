import {
  countdownLayout,
  progressLayout,
  rewardLayout,
  streakLayout,
  type StreakInput,
} from '../layouts';

const input: StreakInput = {
  title: 'የ12 ቀን ተከታታይነት 🔥',
  body: 'ዛሬ አንድ አጭር ጥናት ተከታታይነቱን ያስቀጥላል።',
  countdownLabel: 'የቀረው ጊዜ',
  endsAt: 1_798_578_000_000,
  week: [1, 1, 1, 1, 1, 2, 0],
  weekLabels: ['ሰ', 'ማ', 'ረ', 'ሐ', 'ዓ', 'ቅ', 'እ'],
  weekDescription: '5 of 7 days studied',
  image: 'tray_flame',
  logo: 'tray_logo',
  colors: {
    card: ['#ffffff', '#000000'],
    ink: ['#19191b', '#ffffff'],
    accent: '#ffc529',
    countdown: ['#c2410c', '#fb923c'],
  },
};

it('disappears when the day ends', () => {
  // Android ends a notification with its last countdown, so the layout does not repeat the time.
  expect(JSON.stringify(streakLayout(input))).toContain(`"countdown":${input.endsAt}`);
});

it('leaves room in the 4096 bytes of a push, in Amharic too', () => {
  const bytes = new TextEncoder().encode(JSON.stringify(streakLayout(input))).length;
  expect(bytes).toBeLessThan(2500);
});

it('works without a picture or logo', () => {
  const { title, body, countdownLabel, endsAt, colors } = input;
  const designs = [
    countdownLayout({ title, body, countdownLabel, endsAt, colors }),
    progressLayout({ title, body, value: 3, max: 10, colors }),
    rewardLayout({ title, body, colors: { card: '#5b2bd9', ink: '#ffffff' } }),
  ];
  for (const design of designs) expect(JSON.stringify(design)).not.toContain('"image"');
});
