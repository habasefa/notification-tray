import type { TrayColor, TrayLayout, TrayNode } from './types.ts';

export interface CardInput {
  title: string;
  body: string;
  /** A one-color logo beside the title, in the ink color. A name from the config plugin's `images`, or an https URL. */
  logo?: string;
  /** An image or animation from the config plugin's `images`, or an https URL. */
  image?: string;
}

export interface CardColors {
  card: TrayColor;
  /** Text and the logo, on top of the card. */
  ink: TrayColor;
}

export interface ClockInput {
  /** Shown before the clock, such as "Ends in". */
  countdownLabel: string;
  /** When the clock reaches zero and the notification disappears, in milliseconds since the epoch. */
  endsAt: number;
}

export const clock = (input: ClockInput, ink: TrayColor, color: TrayColor): TrayNode => ({
  row: [
    { text: input.countdownLabel, size: 13, color: ink },
    { space: 5 },
    { countdown: input.endsAt, size: 15, color },
  ],
});

/**
 * The card that all ready-made designs share: text on the left, a picture on
 * the right. `short` is the second line while it is closed.
 */
export function card(
  input: CardInput,
  { card: background, ink }: CardColors,
  parts: {
    short: TrayNode;
    beside?: TrayNode;
    below?: TrayNode;
    titleSize?: number;
    pictureSize?: number;
  }
): TrayLayout {
  const picture = (size: number): TrayNode[] =>
    input.image ? [{ space: 8 }, { image: input.image, size }] : [];
  const logo: TrayNode[] = input.logo
    ? [{ image: input.logo, size: 22, tint: ink }, { space: 7 }]
    : [];

  return {
    v: 1,
    fullCard: true,
    collapsed: {
      row: [
        {
          column: [{ text: input.title, bold: true, size: 15, color: ink }, parts.short],
          flex: true,
        },
        ...picture(40),
      ],
      background,
      padding: [16, 4],
    },
    expanded: {
      column: [
        {
          row: [
            {
              column: [
                {
                  row: [
                    ...logo,
                    {
                      text: input.title,
                      bold: true,
                      size: parts.titleSize ?? 17,
                      lines: 2,
                      color: ink,
                      flex: true,
                    },
                  ],
                },
                { space: 4 },
                { text: input.body, size: 14, lines: 3, color: ink },
                ...(parts.beside ? [{ space: 4 }, parts.beside] : []),
              ],
              flex: true,
            },
            ...picture(parts.pictureSize ?? 84),
          ],
        },
        ...(parts.below ? [{ space: 8 }, parts.below] : []),
      ],
      background,
      padding: [16, 14],
    },
  };
}
