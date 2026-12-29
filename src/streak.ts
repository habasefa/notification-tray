import { card, type CardColors, type CardInput, clock, type ClockInput } from './card.ts';
import type { TrayColor, TrayDotState, TrayLayout } from './types.ts';

export interface StreakInput extends CardInput, ClockInput {
  week: TrayDotState[];
  weekLabels: string[];
  /** Read aloud in place of the week picture. */
  weekDescription: string;
  colors: CardColors & {
    /** Week circles. */
    accent: TrayColor;
    countdown: TrayColor;
  };
}

/** A streak reminder: a mood, a clock and the week so far. */
export function streakLayout(input: StreakInput): TrayLayout {
  const { ink, accent, countdown } = input.colors;
  const time = clock(input, ink, countdown);
  return card(input, input.colors, {
    short: time,
    beside: time,
    below: {
      dots: input.week,
      labels: input.weekLabels,
      size: 24,
      color: accent,
      labelColor: ink,
      label: input.weekDescription,
    },
  });
}
