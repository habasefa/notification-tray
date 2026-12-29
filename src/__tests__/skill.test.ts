import { spawnSync } from 'node:child_process';
import { readFileSync } from 'node:fs';
import path from 'node:path';

const skill = path.join(__dirname, '../../skills/notification-tray');
const script = path.join(skill, 'scripts/check-layout.mjs');

function check(input: unknown, ...args: string[]) {
  const run = spawnSync(process.execPath, [script, '-', ...args], {
    input: JSON.stringify(input),
    encoding: 'utf8',
  });
  return { ok: run.status === 0, output: run.stdout + run.stderr };
}

const layout = (collapsed: unknown) => ({ v: 1, collapsed });

test('every layout in the design guide passes', () => {
  const guide = readFileSync(path.join(skill, 'references/design.md'), 'utf8');
  const examples = [...guide.matchAll(/```json\n([\s\S]*?)```/g)].map((match) => match[1]!);
  expect(examples).toHaveLength(2);
  for (const example of examples) {
    expect(check(JSON.parse(example)).output).toMatch(/^OK/);
  }
});

test.each(['streak', 'countdown', 'progress', 'reward'])(
  'the %s design passes without a warning',
  (name) => {
    const file = path.join(__dirname, `../../android/src/androidTest/assets/${name}.json`);
    const later = readFileSync(file, 'utf8').replaceAll(
      '1000000000000',
      String(Date.now() + 3_600_000)
    );
    expect(check(JSON.parse(later), '--images', 'tray_flame,tray_logo,tray_blaze').output).toMatch(
      /^OK/
    );
  }
);

test('an end after the clock gets a warning', () => {
  const countdown = Date.now() + 60_000;
  const end = (expiresAt: number) => ({ v: 1, collapsed: { row: [{ countdown }] }, expiresAt });
  expect(check(end(countdown + 1000)).output).toContain('below zero');
  expect(check(end(countdown)).output).toMatch(/^OK/);
});

test('an unknown fill is an error', () => {
  const box = { row: [{ text: 'a' }], background: '#5b2bd9' };
  expect(check(layout({ ...box, fill: 'frame' })).output).toMatch(/^OK/);
  expect(check(layout({ ...box, fill: 'framed' })).output).toContain('must be solid, spotlight');
});

test('a picture that leaves no room while closed gets a warning', () => {
  const box = (size: number) => ({ row: [{ image: 'a', size }, { text: 'b' }], padding: [14, 6] });
  expect(check(layout(box(36))).output).toContain('take 48dp of 48dp');
  expect(check(layout(box(34))).output).toMatch(/^OK/);
});

test('a progress bar without a width gets a warning', () => {
  const bar = { progress: 1 };
  expect(check(layout({ row: [{ column: [bar] }] })).output).toContain('has no width');
  expect(check(layout({ row: [{ column: [bar], flex: true }] })).output).toMatch(/^OK/);
});

test.each([
  ['an unknown block', layout({ video: 'x' }), 'needs exactly one of'],
  ['a missing collapsed', { v: 1 }, 'collapsed: is missing'],
  ['another version', { v: 2, collapsed: { text: 'a' } }, 'v: must be 1'],
  ['seconds', layout({ countdown: 1_798_578_000 }), 'looks like seconds'],
  ['a short color', layout({ text: 'a', color: '#fff' }), 'is not #rrggbb'],
  ['http', layout({ image: 'http://a.b/c.png' }), 'an https URL'],
  ['an image that is not bundled', layout({ image: 'tray_other' }), 'is not in --images'],
  ['too many blocks', layout({ row: Array(40).fill({ space: 1 }) }), '41 blocks'],
  ['a push without text', { to: 'x', data: { tray: layout({ text: 'a' }) } }, 'title and body'],
  [
    'a push that is too big',
    { title: 'a', body: 'b', data: { tray: layout({ text: 'ሀ'.repeat(1400) }) } },
    'at most 4096',
  ],
])('%s is refused', (_, input, message) => {
  const { ok, output } = check(input, '--images', 'tray_flame');
  expect(output).toContain(message);
  expect(ok).toBe(false);
});
