import { card, type CardColors, type CardInput, clock, type ClockInput } from './card.ts';
import type { TrayColor, TrayLayout } from './types.ts';

export interface CountdownInput extends CardInput, ClockInput {
  colors: CardColors & { countdown: TrayColor };
}

/** Something that starts or ends soon: an exam, an event, an offer. */
export function countdownLayout(input: CountdownInput): TrayLayout {
  const time = clock(input, input.colors.ink, input.colors.countdown);
  return card(input, input.colors, { short: time, beside: time });
}
