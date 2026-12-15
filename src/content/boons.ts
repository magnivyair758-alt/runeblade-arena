/**
 * Boons (SPEC §6.1): 36 in data. A boon adds to one modifier of the player who picks it; picks
 * stack up to `max`. Boons marked `wired: false` need systems from later phases (parry, decoys,
 * puddles, homing) and are never offered until those land.
 */

/** Player modifiers, stored per slot in World.mods (index = value). */
export const Mod = {
  WeaponDamage: 0,
  SpellDamage: 1,
  BurningBonus: 2,
  KillHeal: 3,
  MaxHp: 4,
  MoveSpeed: 5,
  SpellCooldown: 6,
  DashCooldown: 7,
  ChainJumps: 8,
  FireballSplit: 9,
  FrostStacks: 10,
  ExplosionRadius: 11,
  UltimateCharge: 12,
  DashFrostTrail: 13,
  BurnDps: 14,
  RoomHeal: 15,
} as const;

export const MOD_COUNT = 16;

export type ModId = (typeof Mod)[keyof typeof Mod];

export interface BoonDef {
  readonly id: number;
  /** i18n key prefix: `${key}.name` and `${key}.desc`. */
  readonly key: string;
  readonly mod: ModId;
  /** Added to the modifier per pick. */
  readonly value: number;
  readonly max: number;
  /** Colour family of the card (an element, or gold for general boons). */
  readonly family: 'fire' | 'frost' | 'storm' | 'tide' | 'arcane' | 'blade' | 'life';
  readonly wired: boolean;
}

const b = (
  id: number,
  key: string,
  mod: ModId,
  value: number,
  max: number,
  family: BoonDef['family'],
  wired = true,
): BoonDef => ({
  id,
  key: `boon.${key}`,
  mod,
  value,
  max,
  family,
  wired,
});

export const BOONS: readonly BoonDef[] = [
  b(0, 'keenEdge', Mod.WeaponDamage, 0.15, 3, 'blade'),
  b(1, 'runeFocus', Mod.SpellDamage, 0.15, 3, 'arcane'),
  b(2, 'kindling', Mod.BurningBonus, 0.2, 2, 'fire'),
  b(3, 'emberFeast', Mod.KillHeal, 3, 3, 'life'),
  b(4, 'ironHeart', Mod.MaxHp, 20, 3, 'life'),
  b(5, 'quickstep', Mod.MoveSpeed, 0.1, 2, 'storm'),
  b(6, 'swiftCasting', Mod.SpellCooldown, 0.15, 2, 'arcane'),
  b(7, 'windRunner', Mod.DashCooldown, 0.25, 2, 'storm'),
  b(8, 'forkedSky', Mod.ChainJumps, 2, 2, 'storm'),
  b(9, 'cinderBloom', Mod.FireballSplit, 3, 1, 'fire'),
  b(10, 'deepWinter', Mod.FrostStacks, 1, 1, 'frost'),
  b(11, 'wideBlast', Mod.ExplosionRadius, 0.25, 2, 'fire'),
  b(12, 'stormheart', Mod.UltimateCharge, 0.3, 2, 'arcane'),
  b(13, 'frostWake', Mod.DashFrostTrail, 1, 1, 'frost'),
  b(14, 'searingTouch', Mod.BurnDps, 0.5, 2, 'fire'),
  b(15, 'secondWind', Mod.RoomHeal, 0.15, 2, 'life'),
  // Data for later phases: their systems are not built yet.
  b(16, 'counterQuake', Mod.WeaponDamage, 0, 1, 'blade', false),
  b(17, 'mirrorStep', Mod.MoveSpeed, 0, 1, 'storm', false),
  b(18, 'tidePools', Mod.SpellDamage, 0, 1, 'tide', false),
  b(19, 'winterGrasp', Mod.FrostStacks, 0, 1, 'frost', false),
  b(20, 'spellMirror', Mod.SpellDamage, 0, 1, 'arcane', false),
  b(21, 'longTempest', Mod.UltimateCharge, 0, 1, 'blade', false),
  b(22, 'seekingShards', Mod.FrostStacks, 0, 1, 'frost', false),
  b(23, 'healingMist', Mod.RoomHeal, 0, 1, 'tide', false),
  b(24, 'longCurrent', Mod.ChainJumps, 0, 1, 'storm', false),
  b(25, 'bigBang', Mod.ExplosionRadius, 0, 1, 'fire', false),
  b(26, 'wildSpark', Mod.BurnDps, 0, 1, 'storm', false),
  b(27, 'racingFlames', Mod.BurnDps, 0, 1, 'fire', false),
  b(28, 'oilStride', Mod.DashCooldown, 0, 1, 'fire', false),
  b(29, 'dashStrike', Mod.WeaponDamage, 0, 1, 'blade', false),
  b(30, 'heavyChill', Mod.FrostStacks, 0, 1, 'frost', false),
  b(31, 'thunderclap', Mod.SpellDamage, 0, 1, 'storm', false),
  b(32, 'undertow', Mod.SpellDamage, 0, 1, 'tide', false),
  b(33, 'arcaneEcho', Mod.SpellCooldown, 0, 1, 'arcane', false),
  b(34, 'lastStand', Mod.MaxHp, 0, 1, 'life', false),
  b(35, 'goldenGuard', Mod.KillHeal, 0, 1, 'life', false),
];

export const BOON_COUNT = BOONS.length;
