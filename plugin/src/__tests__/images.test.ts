import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

import { writeImages } from '../index';

let root: string;
let res: string;

beforeEach(() => {
  root = fs.mkdtempSync(path.join(os.tmpdir(), 'tray-'));
  res = path.join(root, 'res');
  fs.writeFileSync(path.join(root, 'sad.png'), 'png');
  fs.writeFileSync(path.join(root, 'sad.webp'), 'webp');
});
afterEach(() => fs.rmSync(root, { recursive: true }));

it('bundles the images and keeps them from the resource shrinker', () => {
  writeImages(res, root, { tray_sad: './sad.png', tray_two: './sad.webp' });
  expect(fs.readdirSync(path.join(res, 'drawable-nodpi'))).toEqual([
    'tray_sad.png',
    'tray_two.webp',
  ]);
  expect(fs.readFileSync(path.join(res, 'raw/ajora_notification_tray_keep.xml'), 'utf8')).toContain(
    'tools:keep="@drawable/tray_sad,@drawable/tray_two"'
  );
});

it('replaces an image that changed its file type', () => {
  writeImages(res, root, { tray_sad: './sad.png' });
  writeImages(res, root, { tray_sad: './sad.webp' });
  expect(fs.readdirSync(path.join(res, 'drawable-nodpi'))).toEqual(['tray_sad.webp']);
});

/** The start of a PNG file, which is all that is read of it. */
function png(name: string, width: number, height: number) {
  const data = Buffer.alloc(40);
  data.writeUInt32BE(0x89504e47, 0);
  data.writeUInt32BE(width, 16);
  data.writeUInt32BE(height, 20);
  fs.writeFileSync(path.join(root, name), data);
  return `./${name}`;
}

it('makes an animation, and removes it when it is no longer used', () => {
  const frames = [png('a.png', 300, 200), png('b.png', 300, 200)];
  writeImages(res, root, { tray_cry: { frames, interval: 120 } });
  expect(fs.readdirSync(path.join(res, 'drawable-nodpi'))).toEqual([
    'ajora_frame_tray_cry_1.png',
    'ajora_frame_tray_cry_2.png',
  ]);
  const list = fs.readFileSync(path.join(res, 'drawable/ajora_animation_tray_cry.xml'), 'utf8');
  expect(list.match(/duration="120"/g)).toHaveLength(2);
  expect(fs.readFileSync(path.join(res, 'raw/ajora_notification_tray_keep.xml'), 'utf8')).toContain(
    '@layout/ajora_animation_tray_cry'
  );

  writeImages(res, root, { tray_cry: './sad.png' });
  expect(fs.readdirSync(path.join(res, 'drawable-nodpi'))).toEqual(['tray_cry.png']);
  expect([
    ...fs.readdirSync(path.join(res, 'drawable')),
    ...fs.readdirSync(path.join(res, 'layout')),
  ]).toEqual([]);
});

it('draws in the Android tests what the plugin writes', () => {
  const tests = path.join(__dirname, '../../../android/src/androidTest/res');
  const frames = Array.from({ length: 6 }, (_, index) =>
    path.join(tests, `drawable-nodpi/ajora_frame_tray_blaze_${index + 1}.webp`)
  );
  writeImages(res, root, { tray_blaze: { frames } });
  for (const file of [
    'drawable/ajora_animation_tray_blaze.xml',
    'layout/ajora_animation_tray_blaze.xml',
  ]) {
    expect(fs.readFileSync(path.join(tests, file), 'utf8')).toBe(
      fs.readFileSync(path.join(res, file), 'utf8')
    );
  }
});

it('explains what is wrong with an animation', () => {
  const write = (frames: string[], interval?: number) => () =>
    writeImages(res, root, { tray_cry: { frames, interval } });
  const small = png('small.png', 100, 100);
  const large = png('large.png', 1500, 1500);
  expect(write([small])).toThrow('needs 2 to 24 frames');
  expect(write([small, small], 10)).toThrow('at least 50');
  expect(write([small, large])).toThrow('same size');
  expect(write([large, large])).toThrow('too large');
  expect(write(['./sad.webp', './sad.webp'])).toThrow('must be a PNG or WebP file to be part');
});

it.each([
  [{ 'Tray-Sad': './sad.png' }, 'cannot be an Android image name'],
  [{ tray_sad: './missing.png' }, 'there is no file'],
  [{ tray_sad: './sad.svg' }, 'must be a PNG'],
])('explains what is wrong with %j', (images, message) => {
  expect(() => writeImages(res, root, images as Record<string, string>)).toThrow(message);
});
