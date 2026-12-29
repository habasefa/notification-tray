import { card, type CardColors, type CardInput } from './card.ts';
import type { TrayColor, TrayLayout } from './types.ts';

export interface ProgressInput extends CardInput {
  value: number;
  /** 100 when absent. */
  max?: number;
  colors: CardColors & {
    /** The filled part of the bar. */
    accent: TrayColor;
  };
}

/**
 * How far something is: a goal, a course, an order. Send it again with the same
 * `tag` to move the bar. Only the first one makes a sound.
 */
export function progressLayout(input: ProgressInput): TrayLayout {
  const bar = { progress: input.value, max: input.max ?? 100, color: input.colors.accent };
  return {
    ...card(input, input.colors, { short: { column: [{ space: 6 }, bar] }, below: bar }),
    alertOnce: true,
  };
}
