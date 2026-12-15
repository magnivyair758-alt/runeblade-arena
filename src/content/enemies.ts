/**
 * Gauntlet enemies (SPEC §6.3) and the Cinderhulk (SPEC §6.4) as data. Distances in world units,
 * times in seconds, speeds in units per second. AI in sim/systems/ai*.ts reads these.
 */

import { Element } from './elements';

export const Species = {
  None: 0,
  Husk: 1,
  Slinger: 2,
  Bulwark: 3,
  Hexer: 4,
  Sparkling: 5,
  Cinderhulk: 6,
} as const;

export type SpeciesId = (typeof Species)[keyof typeof Species];

interface EnemyBase {
  readonly nameKey: string;
  readonly hp: number;
  readonly radius: number;
  readonly speed: number;
  readonly poise: number;
  /** Wave budget points (content/gauntlet). */
  readonly cost: number;
}

export const HUSK = {
  nameKey: 'enemy.husk',
  hp: 100,
  radius: 26,
  speed: 165,
  poise: 24,
  cost: 1,
  /** Starts the lunge wind-up within this distance. */
  lungeRange: 150,
  telegraphS: 0.55,
  lungeSpeed: 640,
  lungeS: 0.17,
  /** Reach of the lunge hit beyond both bodies. */
  reach: 22,
  damage: 8,
  knockback: 320,
  recoveryS: 0.7,
  cooldownS: 1,
} as const satisfies EnemyBase & Record<string, unknown>;

export const SLINGER = {
  nameKey: 'enemy.slinger',
  hp: 60,
  radius: 22,
  speed: 175,
  poise: 14,
  cost: 2,
  keepMin: 300,
  keepMax: 400,
  telegraphS: 0.6,
  shotSpeed: 500,
  shotRadius: 10,
  range: 900,
  damage: 7,
  knockback: 150,
  recoveryS: 0.4,
  cooldownS: 2.4,
} as const satisfies EnemyBase & Record<string, unknown>;

export const BULWARK = {
  nameKey: 'enemy.bulwark',
  hp: 240,
  radius: 34,
  speed: 100,
  poise: 70,
  cost: 4,
  /** Half-angle of the shield's cover in front, degrees. */
  guardDeg: 70,
  /** Share of damage that gets through the shield (heavy hits: guardHeavy). */
  guardScale: 0.15,
  guardHeavy: 0.5,
  bashRange: 120,
  telegraphS: 0.7,
  reach: 70,
  damage: 16,
  knockback: 560,
  recoveryS: 0.9,
  cooldownS: 2,
  /** Seconds the shield stays down after its poise breaks. */
  brokenS: 2.5,
} as const satisfies EnemyBase & Record<string, unknown>;

export const HEXER = {
  nameKey: 'enemy.hexer',
  hp: 75,
  radius: 22,
  speed: 150,
  poise: 14,
  cost: 3,
  fleeRange: 280,
  keepMin: 380,
  keepMax: 540,
  range: 700,
  telegraphS: 1,
  /** Aims where the player will be this far ahead. */
  leadS: 0.35,
  aoeRadius: 100,
  damage: 12,
  element: Element.Fire,
  recoveryS: 0.6,
  cooldownS: 3.2,
} as const satisfies EnemyBase & Record<string, unknown>;

export const SPARKLING = {
  nameKey: 'enemy.sparkling',
  hp: 18,
  radius: 14,
  speed: 240,
  poise: 4,
  /** A pack costs 4 points. */
  cost: 4,
  packMin: 6,
  packMax: 10,
  fuseRange: 56,
  fuseS: 0.5,
  blastRadius: 72,
  damage: 9,
  element: Element.Fire,
} as const satisfies EnemyBase & Record<string, unknown>;

export const CINDERHULK = {
  nameKey: 'boss.cinderhulk',
  hp: 5200,
  radius: 72,
  speed: 85,
  poise: 400,
  cost: 0,
  /** Health fractions where phases 2 and 3 begin. */
  phases: [0.66, 0.33],
  restS: [1.6, 1.25, 1],
  slam: {
    telegraphS: 0.9,
    /** Slam centre ahead of the boss, and its radius. */
    ahead: 100,
    radius: 150,
    damage: 26,
    knockback: 640,
    ringSpeed: 430,
    ringMax: 560,
    ringWidth: 26,
    ringDamage: 14,
    recoveryS: 0.7,
  },
  lava: { telegraphS: 1, radius: 95, lifeS: 6, extra: 2 },
  meteors: { count: 9, everyS: 0.3, telegraphS: 1.1, radius: 90, damage: 20, scatter: 360 },
  /** After this many slams the forge vents: a stagger window. */
  slamsPerVent: 3,
  ventS: 2.2,
  ventBonus: 0.5,
  roarS: 0.9,
  roarRadius: 240,
  roarKnockback: 700,
  staggerS: 1.4,
} as const;

export const ENEMY_DEFS: Readonly<Record<number, EnemyBase>> = {
  [Species.Husk]: HUSK,
  [Species.Slinger]: SLINGER,
  [Species.Bulwark]: BULWARK,
  [Species.Hexer]: HEXER,
  [Species.Sparkling]: SPARKLING,
  [Species.Cinderhulk]: CINDERHULK,
};

/** How many enemies may attack one player at once (SPEC §6.5). */
export const ATTACK_TOKENS = 2;
/** Fighters are briefly untouchable after an enemy hit, so packs cannot lock them down. */
export const HURT_INVULNERABLE_S = 0.7;
