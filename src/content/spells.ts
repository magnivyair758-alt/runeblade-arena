/**
 * Spells, weapon skills and the ultimate as data (SPEC §5.2, §5.3). Effects are resolved by
 * sim/systems/spells.ts by `kind`; every number lives here.
 */

import { Element, type ElementId } from './elements';

export const SpellId = {
  None: 0,
  Fireball: 1,
  IceShards: 2,
  FrostNova: 3,
  ChainLightning: 4,
  Blink: 5,
  TidalWave: 6,
  ManaBurst: 7,
  BladeTempest: 8,
} as const;

export type SpellIdValue = (typeof SpellId)[keyof typeof SpellId];

interface SpellBase {
  readonly id: SpellIdValue;
  /** i18n key of the name. */
  readonly nameKey: string;
  readonly element: ElementId;
  readonly cooldownS: number;
  /** Ticks from the press until the effect happens. */
  readonly castTicks: number;
  /** Ticks after the effect before the caster acts freely (dash cancels them). */
  readonly recoveryTicks: number;
}

export interface ProjectileSpell extends SpellBase {
  readonly kind: 'projectile';
  readonly speed: number;
  readonly radius: number;
  readonly range: number;
  readonly damage: number;
  readonly knockback: number;
  /** Number of projectiles and the total spread between the outer ones, degrees. */
  readonly count: number;
  readonly spreadDeg: number;
  /** Explosion radius on impact or at the end of its flight; 0 for none. */
  readonly explodeRadius: number;
  /** Chilled stacks applied per hit (frost). */
  readonly stacks: number;
}

export interface NovaSpell extends SpellBase {
  readonly kind: 'nova';
  readonly radius: number;
  readonly damage: number;
  readonly knockback: number;
  readonly stacks: number;
}

export interface ChainSpell extends SpellBase {
  readonly kind: 'chain';
  readonly range: number;
  /** Half-width of the cone around the aim used to pick the first target, degrees. */
  readonly coneDeg: number;
  readonly damage: number;
  readonly jumps: number;
  readonly jumpRadius: number;
}

export interface BlinkSpell extends SpellBase {
  readonly kind: 'blink';
  readonly distance: number;
  readonly invulnerableS: number;
}

export interface WaveSpell extends SpellBase {
  readonly kind: 'wave';
  readonly speed: number;
  readonly range: number;
  /** Half the width of the wave front. */
  readonly halfWidth: number;
  readonly thickness: number;
  readonly damage: number;
  readonly knockback: number;
}

export interface TempestSpell extends SpellBase {
  readonly kind: 'tempest';
  readonly durationS: number;
  readonly blades: number;
  readonly orbitRadius: number;
  readonly bladeRadius: number;
  /** Turns per second. */
  readonly spin: number;
  readonly damage: number;
  /** Seconds before the blades can hit the same target again. */
  readonly rehitS: number;
  readonly moveBonus: number;
}

export type SpellDef =
  ProjectileSpell | NovaSpell | ChainSpell | BlinkSpell | WaveSpell | TempestSpell;

export const FIREBALL: ProjectileSpell = {
  id: SpellId.Fireball,
  nameKey: 'spell.fireball',
  kind: 'projectile',
  element: Element.Fire,
  cooldownS: 5,
  castTicks: 8,
  recoveryTicks: 10,
  speed: 700,
  radius: 16,
  range: 900,
  damage: 22,
  knockback: 260,
  count: 1,
  spreadDeg: 0,
  explodeRadius: 70,
  stacks: 0,
};

export const ICE_SHARDS: ProjectileSpell = {
  id: SpellId.IceShards,
  nameKey: 'spell.iceShards',
  kind: 'projectile',
  element: Element.Frost,
  cooldownS: 4,
  castTicks: 5,
  recoveryTicks: 8,
  speed: 900,
  radius: 9,
  range: 620,
  damage: 10,
  knockback: 90,
  count: 3,
  spreadDeg: 16,
  explodeRadius: 0,
  stacks: 1,
};

export const FROST_NOVA: NovaSpell = {
  id: SpellId.FrostNova,
  nameKey: 'spell.frostNova',
  kind: 'nova',
  element: Element.Frost,
  cooldownS: 10,
  castTicks: 8,
  recoveryTicks: 12,
  radius: 170,
  damage: 12,
  knockback: 180,
  stacks: 2,
};

export const CHAIN_LIGHTNING: ChainSpell = {
  id: SpellId.ChainLightning,
  nameKey: 'spell.chainLightning',
  kind: 'chain',
  element: Element.Storm,
  cooldownS: 7,
  castTicks: 6,
  recoveryTicks: 10,
  range: 400,
  coneDeg: 45,
  damage: 16,
  jumps: 4,
  jumpRadius: 230,
};

export const BLINK: BlinkSpell = {
  id: SpellId.Blink,
  nameKey: 'spell.blink',
  kind: 'blink',
  element: Element.Storm,
  cooldownS: 6,
  castTicks: 1,
  recoveryTicks: 4,
  distance: 220,
  invulnerableS: 0.15,
};

export const TIDAL_WAVE: WaveSpell = {
  id: SpellId.TidalWave,
  nameKey: 'spell.tidalWave',
  kind: 'wave',
  element: Element.Tide,
  cooldownS: 9,
  castTicks: 10,
  recoveryTicks: 12,
  speed: 560,
  range: 560,
  halfWidth: 120,
  thickness: 28,
  damage: 10,
  knockback: 560,
};

/** Arcane Staff weapon skill: push-back nova (SPEC §5.1). */
export const MANA_BURST: NovaSpell = {
  id: SpellId.ManaBurst,
  nameKey: 'spell.manaBurst',
  kind: 'nova',
  element: Element.Arcane,
  cooldownS: 5,
  castTicks: 6,
  recoveryTicks: 10,
  radius: 160,
  damage: 6,
  knockback: 520,
  stacks: 0,
};

export const BLADE_TEMPEST: TempestSpell = {
  id: SpellId.BladeTempest,
  nameKey: 'spell.bladeTempest',
  kind: 'tempest',
  element: Element.Physical,
  cooldownS: 0,
  castTicks: 8,
  recoveryTicks: 6,
  durationS: 5,
  blades: 8,
  orbitRadius: 92,
  bladeRadius: 18,
  spin: 1.1,
  damage: 12,
  rehitS: 0.4,
  moveBonus: 0.3,
};

/** Every spell by id, for systems that look one up from stored state. */
export const SPELLS: Readonly<Record<number, SpellDef>> = {
  [SpellId.Fireball]: FIREBALL,
  [SpellId.IceShards]: ICE_SHARDS,
  [SpellId.FrostNova]: FROST_NOVA,
  [SpellId.ChainLightning]: CHAIN_LIGHTNING,
  [SpellId.Blink]: BLINK,
  [SpellId.TidalWave]: TIDAL_WAVE,
  [SpellId.ManaBurst]: MANA_BURST,
  [SpellId.BladeTempest]: BLADE_TEMPEST,
};
