import { card, type CardColors, type CardInput } from './card.ts';
import type { TrayLayout } from './types.ts';

export interface RewardInput extends CardInput {
  colors: CardColors;
}

/** Something to celebrate: a level, a badge, a win. The title and the picture are larger than in the others. */
export function rewardLayout(input: RewardInput): TrayLayout {
  const { ink } = input.colors;
  return card(input, input.colors, {
    short: { text: input.body, size: 13, color: ink },
    titleSize: 22,
    pictureSize: 100,
  });
}
