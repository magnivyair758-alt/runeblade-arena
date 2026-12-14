/**
 * Element reactions (SPEC §4.6) as a table: which element meets which status, in priority order.
 * This module decides the reaction and changes statuses; damage.ts deals the damage and the
 * aftermath (blasts, chains, shards). Wildfire starts in zones.ts, where fire meets grass.
 */

import { Element, type ElementId } from '../../content/elements';
import { REACTION, Reaction, STATUS, type ReactionId } from '../../content/statuses';
import { secondsToTicks } from '../../content/tuning';
import type { ActorStore } from '../actors';

/** Statuses a reaction rule can require. */
export type StatusKey = 'burning' | 'frozen' | 'wet' | 'oiled';

export interface ReactionRule {
  readonly id: ReactionId;
  readonly element: ElementId;
  readonly needs: StatusKey;
  /** Only heavy hits trigger it (Shatter). */
  readonly heavyOnly: boolean;
  /** Damage multiplier on the triggering hit. */
  readonly multiplier: number;
}

/** Checked top to bottom; the first match wins (one reaction per hit). */
export const REACTION_RULES: readonly ReactionRule[] = [
  { id: Reaction.Ignition, element: Element.Fire, needs: 'oiled', heavyOnly: false, multiplier: 1 },
  { id: Reaction.Steam, element: Element.Fire, needs: 'frozen', heavyOnly: false, multiplier: 1 },
  {
    id: Reaction.Conduction,
    element: Element.Storm,
    needs: 'wet',
    heavyOnly: false,
    multiplier: REACTION.conduction.multiplier,
  },
  { id: Reaction.Spark, element: Element.Storm, needs: 'oiled', heavyOnly: false, multiplier: 1 },
  {
    id: Reaction.FlashFreeze,
    element: Element.Frost,
    needs: 'wet',
    heavyOnly: false,
    multiplier: 1,
  },
  { id: Reaction.Douse, element: Element.Tide, needs: 'burning', heavyOnly: false, multiplier: 1 },
  {
    id: Reaction.Shatter,
    element: Element.Physical,
    needs: 'frozen',
    heavyOnly: true,
    multiplier: REACTION.shatter.multiplier,
  },
];

export const TICKS = {
  burning: secondsToTicks(STATUS.burning.durationS),
  chilled: secondsToTicks(STATUS.chilled.durationS),
  frozen: secondsToTicks(STATUS.frozen.durationS),
  shocked: secondsToTicks(STATUS.shocked.stunS),
  wet: secondsToTicks(STATUS.wet.durationS),
  oiled: secondsToTicks(STATUS.oiled.durationS),
  rooted: secondsToTicks(STATUS.rooted.durationS),
  dotPulse: secondsToTicks(STATUS.dotPulseS),
  steam: secondsToTicks(REACTION.steam.durationS),
} as const;

/** The rule a hit triggers on actor i, or null. */
export function findReaction(
  a: ActorStore,
  i: number,
  element: ElementId,
  heavy: boolean,
): ReactionRule | null {
  for (const rule of REACTION_RULES) {
    if (rule.element !== element || (rule.heavyOnly && !heavy)) continue;
    if (a[rule.needs][i] > 0) return rule;
  }
  return null;
}

/** Status changes a reaction makes before the hit lands. */
export function consumeStatuses(a: ActorStore, i: number, reaction: ReactionId): void {
  switch (reaction) {
    case Reaction.Ignition:
      a.oiled[i] = 0;
      break;
    case Reaction.Steam:
    case Reaction.Shatter:
      a.frozen[i] = 0;
      a.chilled[i] = 0;
      a.chillStacks[i] = 0;
      break;
    case Reaction.FlashFreeze:
      a.wet[i] = 0;
      a.chillStacks[i] = 0;
      a.chilled[i] = 0;
      a.frozen[i] = TICKS.frozen;
      break;
    case Reaction.Douse:
      a.burning[i] = 0;
      break;
    default:
      break;
  }
}

/**
 * The status an element leaves on a target (SPEC §4.5). Returns the Status id it applied, or 0.
 * `reaction` is the reaction this hit triggered (0 for none): some reactions use up the element.
 */
export function applyElementStatus(
  a: ActorStore,
  i: number,
  source: number,
  element: ElementId,
  stacks: number,
  reaction: number,
): number {
  switch (element) {
    case Element.Fire:
      if (reaction === Reaction.Steam) return 0;
      if (a.wet[i] > 0) {
        // Water puts the fire out before it takes.
        a.wet[i] = 0;
        return 0;
      }
      a.burning[i] = TICKS.burning;
      a.burnSource[i] = source;
      return 1;
    case Element.Frost: {
      if (reaction === Reaction.FlashFreeze || stacks <= 0) return reaction ? 3 : 0;
      const total = a.chillStacks[i] + stacks;
      if (total >= STATUS.chilled.freezeAt) {
        a.chillStacks[i] = 0;
        a.chilled[i] = 0;
        a.frozen[i] = TICKS.frozen;
        return 3;
      }
      a.chillStacks[i] = total;
      a.chilled[i] = TICKS.chilled;
      return 2;
    }
    case Element.Storm:
      a.stunned[i] = Math.max(a.stunned[i], TICKS.shocked);
      if (reaction === Reaction.Spark) {
        a.burning[i] = TICKS.burning;
        a.burnSource[i] = source;
      }
      return 4;
    case Element.Tide:
      a.burning[i] = 0;
      a.wet[i] = TICKS.wet;
      return 5;
    case Element.Nature:
      a.rooted[i] = TICKS.rooted;
      return 7;
    default:
      return 0;
  }
}
