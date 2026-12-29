#!/usr/bin/env node
// Checks a notification layout against the limits of @ajora/notification-tray.
// Usage: node check-layout.mjs <file.json | -> [--images name,name]
// The file holds the layout itself, or a push with the layout in data.tray.
import { readFileSync } from 'node:fs';

const BLOCKS = {
  row: ['flex', 'background', 'fill', 'padding'],
  column: ['flex', 'background', 'fill', 'padding'],
  text: ['size', 'color', 'bold', 'lines', 'flex'],
  image: ['size', 'label', 'tint'],
  countdown: ['size', 'color'],
  progress: ['max', 'color'],
  dots: ['labels', 'size', 'color', 'labelColor', 'label'],
  space: [],
};
const SIZES = { text: [8, 40], image: [8, 160], countdown: [8, 40], dots: [8, 40] };
const MAX_BYTES = 4096;

const errors = [];
const warnings = [];

const args = process.argv.slice(2);
const at = args.indexOf('--images');
const images = at < 0 ? null : (args.splice(at, 2)[1] ?? '').split(',');
if (args.length !== 1) {
  console.error('Usage: node check-layout.mjs <file.json | -> [--images name,name]');
  process.exit(2);
}

let input;
try {
  input = JSON.parse(readFileSync(args[0] === '-' ? 0 : args[0], 'utf8'));
} catch (error) {
  console.error(`Could not read ${args[0]}: ${error.message}`);
  process.exit(2);
}
const isPush = input?.data?.tray !== undefined;
const layout = isPush ? input.data.tray : input;

const isObject = (value) => typeof value === 'object' && value !== null && !Array.isArray(value);

function color(value, path) {
  const values = Array.isArray(value) ? value : [value];
  if (Array.isArray(value) && value.length !== 2)
    errors.push(`${path}: needs a light and a dark color`);
  for (const one of values) {
    if (!/^#([0-9a-f]{6}|[0-9a-f]{8})$/i.test(one))
      errors.push(`${path}: ${JSON.stringify(one)} is not #rrggbb or #aarrggbb`);
  }
}

function range(value, [min, max], path) {
  if (typeof value !== 'number') errors.push(`${path}: must be a number`);
  else if (value < min || value > max)
    warnings.push(`${path}: ${value} will be changed to fit ${min} to ${max}`);
}

function time(value, path) {
  if (!Number.isInteger(value)) errors.push(`${path}: must be whole milliseconds since the epoch`);
  else if (value < 100_000_000_000)
    errors.push(`${path}: ${value} looks like seconds, use milliseconds`);
  else if (value <= Date.now())
    warnings.push(`${path}: is in the past, so the standard notification would show`);
}

/** The height in dp that a picture needs, with the padding around it. */
function tallest(node) {
  if (!isObject(node)) return 0;
  if ('image' in node) return node.size ?? 40;
  const children = [node.row ?? node.column ?? []].flat().map(tallest);
  const inside = Math.max(0, ...children);
  return inside && inside + 2 * ([node.padding ?? 0].flat().at(-1) || 0);
}

/** The earliest clock in a block. */
function earliest(node) {
  if (!isObject(node)) return Infinity;
  if ('countdown' in node) return node.countdown;
  return Math.min(Infinity, ...[node.row ?? node.column ?? []].flat().map(earliest));
}

let count = 0;
function block(node, path, depth, inRow, isWide = true) {
  if (!isObject(node)) return void errors.push(`${path}: must be a block`);
  count += 1;
  if (depth > 6) errors.push(`${path}: nested deeper than 6 levels`);
  const kinds = Object.keys(BLOCKS).filter((kind) => kind in node);
  if (kinds.length !== 1) {
    return void errors.push(
      `${path}: needs exactly one of ${Object.keys(BLOCKS).join(', ')}, has ${Object.keys(node).join(', ') || 'nothing'}`
    );
  }
  const [kind] = kinds;
  const value = node[kind];
  for (const key of Object.keys(node)) {
    if (key !== kind && !BLOCKS[kind].includes(key))
      warnings.push(`${path}.${key}: ${kind} has no such option`);
  }
  for (const key of ['color', 'background', 'tint', 'labelColor']) {
    if (node[key] != null && BLOCKS[kind].includes(key)) color(node[key], `${path}.${key}`);
  }
  if (node.size !== undefined && SIZES[kind]) range(node.size, SIZES[kind], `${path}.size`);
  if (
    node.fill !== undefined &&
    !['solid', 'spotlight', 'frame', 'glow', 'fade'].includes(node.fill)
  )
    errors.push(`${path}.fill: must be solid, spotlight, frame, glow or fade`);
  if (node.fill && !node.background) warnings.push(`${path}.fill: does nothing without background`);
  if (node.flex && !inRow) warnings.push(`${path}.flex: only works on a block inside a row`);

  if (kind === 'row' || kind === 'column') {
    if (!Array.isArray(value)) return void errors.push(`${path}.${kind}: must be a list of blocks`);
    if (Array.isArray(node.padding) && node.padding.length !== 2)
      errors.push(`${path}.padding: needs [horizontal, vertical]`);
    for (const one of [node.padding ?? 0].flat()) range(one, [0, 32], `${path}.padding`);
    const wide = !inRow || node.flex === true;
    value.forEach((child, index) =>
      block(child, `${path}.${kind}[${index}]`, depth + 1, kind === 'row', isWide && wide)
    );
  } else if (kind === 'text') {
    if (typeof value !== 'string') errors.push(`${path}.text: must be text`);
    else if (value.length > 500) warnings.push(`${path}.text: is cut off after 500 characters`);
    if (node.lines !== undefined) range(node.lines, [1, 6], `${path}.lines`);
  } else if (kind === 'image') {
    const isUrl = String(value).startsWith('https://');
    if (!isUrl && !/^[a-z][a-z0-9_]*$/.test(value))
      errors.push(`${path}.image: needs a bundled name or an https URL`);
    else if (!isUrl && images && !images.includes(value))
      errors.push(`${path}.image: ${value} is not in --images`);
  } else if (kind === 'countdown') {
    time(value, `${path}.countdown`);
  } else if (kind === 'progress') {
    range(value, [0, node.max ?? 100], `${path}.progress`);
    if (inRow || !isWide)
      warnings.push(`${path}.progress: has no width in a row. Put it in a column with flex: true`);
    if (node.max !== undefined && !(node.max > 0)) errors.push(`${path}.max: must be above 0`);
  } else if (kind === 'dots') {
    if (!Array.isArray(value) || value.length < 1 || value.length > 14)
      errors.push(`${path}.dots: needs 1 to 14 items`);
    else if (!value.every((state) => [0, 1, 2].includes(state)))
      errors.push(`${path}.dots: each item is 0, 1 or 2`);
    if (node.color == null) errors.push(`${path}.color: dots need a color`);
    if (node.label == null)
      warnings.push(`${path}.label: screen readers have nothing to read aloud`);
  } else {
    range(value, [0, 64], `${path}.space`);
  }
}

if (!isObject(layout)) {
  errors.push('layout: must be an object');
} else {
  if (layout.v !== 1) errors.push('v: must be 1');
  for (const key of Object.keys(layout)) {
    if (!['v', 'collapsed', 'expanded', 'expiresAt', 'fullCard', 'alertOnce'].includes(key))
      warnings.push(`${key}: a layout has no such option`);
  }
  const clock = Math.min(earliest(layout.collapsed), earliest(layout.expanded));
  if (typeof layout.expiresAt === 'number' && layout.expiresAt > clock)
    warnings.push('expiresAt: is after a countdown, which would go on below zero');
  if (layout.collapsed == null) errors.push('collapsed: is missing');
  else {
    block(layout.collapsed, 'collapsed', 1, false);
    // With fullCard, Android 12 and newer leave the padding out unless the background is one strong
    // color, and older versions have more height.
    const { background } = layout.collapsed ?? {};
    const isOwnCard = layout.fullCard && typeof background !== 'string';
    const height = isOwnCard ? 0 : tallest(layout.collapsed);
    if (height >= 48)
      warnings.push(
        `collapsed: a picture and its padding take ${height}dp of 48dp, so all text shrinks`
      );
  }
  if (layout.expanded != null) block(layout.expanded, 'expanded', 1, false);
  if (layout.expiresAt != null) time(layout.expiresAt, 'expiresAt');
  if (count > 40) errors.push(`layout: ${count} blocks, at most 40`);
}
if (isPush && !(input.title && input.body))
  errors.push('push: send title and body too, for phones that cannot draw the design');

const bytes = Buffer.byteLength(JSON.stringify(input));
if (bytes > MAX_BYTES)
  errors.push(
    `${isPush ? 'push' : 'layout'}: ${bytes} bytes, at most ${MAX_BYTES} for the whole push`
  );
else if (!isPush && bytes > 2500)
  warnings.push(`layout: ${bytes} bytes leaves little room for the rest of the push`);

for (const line of errors) console.log(`error    ${line}`);
for (const line of warnings) console.log(`warning  ${line}`);
console.log(
  errors.length
    ? `\nThe phone would not show this design as intended.`
    : `OK: ${count} blocks, ${bytes} bytes.`
);
process.exit(errors.length ? 1 : 0);
