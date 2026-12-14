/**
 * Status effect and reaction numbers (SPEC §4.5, §4.6). Durations in seconds, damage per second,
 * radii in world units. Systems convert to ticks once at load.
 */

export interface StatusTuning {
  readonly burning: { readonly durationS: number; readonly dps: number };
  readonly chilled: {
    readonly durationS: number;
    /** Move and attack speed lost while chilled. */
    readonly slow: number;
    /** Stacks that turn into Frozen. */
    readonly freezeAt: number;
  };
  readonly frozen: { readonly durationS: number };
  readonly shocked: { readonly stunS: number };
  readonly wet: { readonly durationS: number };
  readonly oiled: { readonly durationS: number };
  readonly rooted: { readonly durationS: number };
  readonly shielded: { readonly maxS: number };
  /** Damage over time is dealt in pulses this far apart, so numbers stay readable. */
  readonly dotPulseS: number;
}

export interface ReactionTuning {
  readonly ignition: {
    readonly damage: number;
    readonly radius: number;
    readonly knockback: number;
  };
  readonly conduction: { readonly multiplier: number; readonly chainRadius: number };
  readonly steam: { readonly durationS: number; readonly radius: number; readonly dps: number };
  readonly shatter: {
    readonly multiplier: number;
    readonly shardDamage: number;
    readonly shardRadius: number;
  };
  readonly wildfire: {
    /** Seconds before fire jumps to a touching patch of grass or vines. */
    readonly spreadS: number;
    /** Seconds a patch burns before it is ash. */
    readonly burnS: number;
    /** Seconds until burnt grass grows back in Training. */
    readonly regrowS: number;
  };
}

export const STATUS: StatusTuning = {
  burning: { durationS: 3, dps: 4 },
  chilled: { durationS: 4, slow: 0.3, freezeAt: 3 },
  frozen: { durationS: 1.2 },
  shocked: { stunS: 0.25 },
  wet: { durationS: 5 },
  oiled: { durationS: 6 },
  rooted: { durationS: 1 },
  shielded: { maxS: 4 },
  dotPulseS: 0.5,
};

export const REACTION: ReactionTuning = {
  ignition: { damage: 40, radius: 90, knockback: 420 },
  conduction: { multiplier: 1.5, chainRadius: 160 },
  steam: { durationS: 3, radius: 110, dps: 2 },
  shatter: { multiplier: 1.5, shardDamage: 10, shardRadius: 140 },
  wildfire: { spreadS: 0.35, burnS: 2.5, regrowS: 8 },
};

/** Reaction ids, shared by the sim, events, popups and sounds. */
export const Reaction = {
  Ignition: 1,
  Conduction: 2,
  Steam: 3,
  Shatter: 4,
  Douse: 5,
  FlashFreeze: 6,
  Spark: 7,
  Wildfire: 8,
} as const;

export type ReactionId = (typeof Reaction)[keyof typeof Reaction];

/** i18n key of each reaction's one-word popup. */
export const REACTION_KEYS = {
  1: 'reaction.ignition',
  2: 'reaction.conduction',
  3: 'reaction.steam',
  4: 'reaction.shatter',
  5: 'reaction.douse',
  6: 'reaction.flashFreeze',
  7: 'reaction.spark',
  8: 'reaction.wildfire',
} as const satisfies Record<ReactionId, string>;
