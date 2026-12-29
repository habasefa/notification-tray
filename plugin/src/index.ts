import { type ConfigPlugin, createRunOncePlugin, withDangerousMod } from 'expo/config-plugins';
import fs from 'node:fs';
import path from 'node:path';

export interface NotificationTrayPluginProps {
  /** Drawable names, and the PNG, WebP or JPEG file in the project for each, or an animation. */
  images?: Record<string, string | TrayAnimation>;
}

/** Pictures that repeat for as long as the notification is on screen. */
export interface TrayAnimation {
  /** 2 to 24 PNG or WebP files of the same size, in order. */
  frames: string[];
  /** How long each one shows, in milliseconds. 150 when absent. */
  interval?: number;
}

const EXTENSIONS = ['.png', '.webp', '.jpg', '.jpeg'];
const LARGE_FILE_BYTES = 300 * 1024;
/** The system's own process keeps every frame in memory, 4 bytes a pixel. */
const MAX_ANIMATION_BYTES = 16_000_000;

/** Copies `images` into an Android resource folder and protects them from the resource shrinker. */
export function writeImages(
  res: string,
  projectRoot: string,
  images: Record<string, string | TrayAnimation>
) {
  const drawables = path.join(res, 'drawable-nodpi');
  fs.mkdirSync(drawables, { recursive: true });
  fs.mkdirSync(path.join(res, 'raw'), { recursive: true });

  for (const folder of ['drawable', 'drawable-nodpi', 'layout']) {
    const directory = path.join(res, folder);
    fs.mkdirSync(directory, { recursive: true });
    for (const file of fs.readdirSync(directory)) {
      if (/^ajora_(frame|animation)_/.test(file)) fs.rmSync(path.join(directory, file));
    }
  }

  const copy = (name: string, resource: string, file: string) => {
    const source = path.resolve(projectRoot, file);
    const extension = path.extname(file).toLowerCase();
    if (!EXTENSIONS.includes(extension)) {
      throw new Error(`@ajora/notification-tray: ${file} must be a PNG, WebP or JPEG file.`);
    }
    if (!fs.existsSync(source)) {
      throw new Error(`@ajora/notification-tray: there is no file ${file} for "${name}".`);
    }
    if (fs.statSync(source).size > LARGE_FILE_BYTES) {
      console.warn(
        `@ajora/notification-tray: ${file} is large. 640 pixels is enough for any phone.`
      );
    }
    fs.copyFileSync(source, path.join(drawables, resource + extension));
    return source;
  };

  const keep: string[] = [];
  for (const [name, image] of Object.entries(images)) {
    if (!/^[a-z][a-z0-9_]*$/.test(name)) {
      throw new Error(
        `@ajora/notification-tray: "${name}" cannot be an Android image name. Use lowercase letters, digits and underscores, and start with a letter.`
      );
    }
    // A leftover with another extension would be a second drawable of the same name.
    for (const other of EXTENSIONS) fs.rmSync(path.join(drawables, name + other), { force: true });
    if (typeof image === 'string') {
      copy(name, name, image);
      keep.push(`@drawable/${name}`);
      continue;
    }

    const { frames, interval = 150 } = image;
    if (!Array.isArray(frames) || frames.length < 2 || frames.length > 24) {
      throw new Error(`@ajora/notification-tray: the animation "${name}" needs 2 to 24 frames.`);
    }
    if (!Number.isInteger(interval) || interval < 50) {
      throw new Error(
        `@ajora/notification-tray: the interval of "${name}" must be at least 50 milliseconds.`
      );
    }
    const sizes = frames.map((file, index) =>
      readSize(copy(name, frameName(name, index), file), file)
    );
    const { width, height } = sizes[0]!;
    if (sizes.some((size) => size.width !== width || size.height !== height)) {
      throw new Error(
        `@ajora/notification-tray: the frames of "${name}" must all have the same size.`
      );
    }
    if (width * height * 4 * frames.length > MAX_ANIMATION_BYTES) {
      throw new Error(
        `@ajora/notification-tray: "${name}" is too large, with ${frames.length} frames of ${width}x${height}. Use fewer frames, or 400 pixels.`
      );
    }
    fs.writeFileSync(
      path.join(res, `drawable/ajora_animation_${name}.xml`),
      animationXml(name, frames.length, interval)
    );
    fs.writeFileSync(path.join(res, `layout/ajora_animation_${name}.xml`), layoutXml(name));
    keep.push(`@drawable/${frameName(name, 0)}`, `@layout/ajora_animation_${name}`);
  }

  // The names appear only in pushes, so the shrinker would remove the images as unused.
  fs.writeFileSync(
    path.join(res, 'raw/ajora_notification_tray_keep.xml'),
    `<?xml version="1.0" encoding="utf-8"?>\n<resources xmlns:tools="http://schemas.android.com/tools" tools:keep="${keep.join(',')}" />\n`
  );
}

const frameName = (name: string, index: number) => `ajora_frame_${name}_${index + 1}`;

const animationXml = (
  name: string,
  frames: number,
  interval: number
) => `<?xml version="1.0" encoding="utf-8"?>
<animation-list xmlns:android="http://schemas.android.com/apk/res/android" android:oneshot="false">
${Array.from({ length: frames }, (_, index) => `  <item android:drawable="@drawable/${frameName(name, index)}" android:duration="${interval}" />`).join('\n')}
</animation-list>
`;

/**
 * A push can only choose between layouts, so every animation has its own.
 *
 * A ProgressBar is the one view in the tray that plays a drawable by itself. It
 * repaints in place, where a ViewFlipper makes the whole tray measure again on
 * every frame. The empty view beside it has the size, which a push can set.
 */
const layoutXml = (name: string) => `<?xml version="1.0" encoding="utf-8"?>
<RelativeLayout xmlns:android="http://schemas.android.com/apk/res/android"
  android:id="@+id/ajora_tray_node"
  android:layout_width="wrap_content"
  android:layout_height="wrap_content">
  <FrameLayout
    android:id="@+id/ajora_tray_size"
    android:layout_width="wrap_content"
    android:layout_height="wrap_content" />
  <ProgressBar
    android:id="@+id/ajora_tray_animation"
    style="@android:style/Widget.ProgressBar"
    android:layout_width="wrap_content"
    android:layout_height="wrap_content"
    android:layout_alignLeft="@id/ajora_tray_size"
    android:layout_alignTop="@id/ajora_tray_size"
    android:layout_alignRight="@id/ajora_tray_size"
    android:layout_alignBottom="@id/ajora_tray_size"
    android:importantForAccessibility="no"
    android:indeterminate="true"
    android:indeterminateDrawable="@drawable/ajora_animation_${name}" />
</RelativeLayout>
`;

/** Width and height from the header of a PNG or WebP file. */
function readSize(source: string, file: string): { width: number; height: number } {
  const data = fs.readFileSync(source);
  if (data.length > 30 && data.readUInt32BE(0) === 0x89504e47) {
    return { width: data.readUInt32BE(16), height: data.readUInt32BE(20) };
  }
  if (data.length > 30 && data.toString('latin1', 8, 12) === 'WEBP') {
    const kind = data.toString('latin1', 12, 16);
    if (kind === 'VP8X')
      return { width: data.readUIntLE(24, 3) + 1, height: data.readUIntLE(27, 3) + 1 };
    if (kind === 'VP8 ')
      return { width: data.readUInt16LE(26) & 0x3fff, height: data.readUInt16LE(28) & 0x3fff };
    if (kind === 'VP8L') {
      const bits = data.readUInt32LE(21);
      return { width: (bits & 0x3fff) + 1, height: ((bits >>> 14) & 0x3fff) + 1 };
    }
  }
  throw new Error(
    `@ajora/notification-tray: ${file} must be a PNG or WebP file to be part of an animation.`
  );
}

const withNotificationTray: ConfigPlugin<NotificationTrayPluginProps | void> = (config, props) =>
  withDangerousMod(config, [
    'android',
    (mod) => {
      const { platformProjectRoot, projectRoot } = mod.modRequest;
      writeImages(
        path.join(platformProjectRoot, 'app/src/main/res'),
        projectRoot,
        props?.images ?? {}
      );
      return mod;
    },
  ]);

const pkg = require('../../package.json') as { name: string; version: string };

export default createRunOncePlugin(withNotificationTray, pkg.name, pkg.version);
