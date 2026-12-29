/** `#rrggbb`, `#aarrggbb`, or a light and dark pair that follows the phone's theme. */
export type TrayColor = string | [light: string, dark: string];

/**
 * - `solid`: the same everywhere
 * - `spotlight`: brightest behind a picture at the end, deeper toward the start
 * - `frame`: solid inside a thin line, with a gap between them
 * - `glow`: strong at the edges and clear in the middle
 * - `fade`: grows from clear at the start to strong at the end
 *
 * Text on `glow` and `fade` is mostly on the notification itself, so it needs
 * a light and dark pair. Before Android 12 those two are an even, light wash,
 * and the others are `solid`.
 */
export type TrayFill = 'solid' | 'spotlight' | 'frame' | 'glow' | 'fade';

export interface TrayBoxProps {
  /** Take the width that is left in the row. */
  flex?: boolean;
  background?: TrayColor;
  /** How the background's color is spread. `solid` when absent. */
  fill?: TrayFill;
  /** In dp, up to 32. */
  padding?: number | [horizontal: number, vertical: number];
}

/** 0 is empty, 1 is done, 2 is the current one. */
export type TrayDotState = 0 | 1 | 2;

export type TrayNode =
  | ({ row: TrayNode[] } & TrayBoxProps)
  | ({ column: TrayNode[] } & TrayBoxProps)
  | {
      text: string;
      /** In sp, 8 to 40. 14 when absent. */
      size?: number;
      color?: TrayColor;
      bold?: boolean;
      /** 1 to 6 lines, then the text is cut off. 1 when absent. */
      lines?: number;
      flex?: boolean;
    }
  | {
      /** The name of an image or animation in the config plugin's `images`, or an https URL. */
      image: string;
      /** The longer side in dp, 8 to 160. 40 when absent. */
      size?: number;
      /** Read aloud by a screen reader. Leave it out for decoration. */
      label?: string;
      /** Paints the whole image in one color. */
      tint?: TrayColor;
    }
  | {
      /** Counts down to this moment, in milliseconds since the epoch. */
      countdown: number;
      size?: number;
      color?: TrayColor;
    }
  | { progress: number; max?: number; color?: TrayColor }
  | {
      /** 1 to 14 circles. */
      dots: TrayDotState[];
      labels?: string[];
      /** Diameter in dp, 8 to 40. 26 when absent. */
      size?: number;
      color: TrayColor;
      /** For the labels and the empty circles. */
      labelColor?: TrayColor;
      /** Read aloud by a screen reader in place of the picture. */
      label?: string;
    }
  | { space: number };

/** The `data.tray` object of a push. */
export interface TrayLayout {
  v: 1;
  /** Shown first. Android 12 and newer leave 48dp of height for it. */
  collapsed: TrayNode;
  /** Shown when the notification is opened up. Up to 252dp high. */
  expanded?: TrayNode;
  /**
   * When the notification disappears, in milliseconds since the epoch.
   * The end of the last countdown when absent.
   */
  expiresAt?: number;
  /**
   * Make a sound only the first time. A push with the `tag` of one that is
   * still showing replaces it, and otherwise alerts again.
   */
  alertOnce?: boolean;
  /**
   * Use the whole notification as the card, not a card inside it.
   *
   * Up to Android 11 the layout then covers everything, unless the notification
   * has buttons. Newer versions always draw the card and the app's icon
   * themselves, so there the outer `background` and `padding` are left out.
   */
  fullCard?: boolean;
}
