/**
 * Weapon and attack data (SPEC §4.4, §5.1). Every attack is data: frame timings in 60 Hz ticks,
 * hitbox shape, damage, knockback, poise damage, hit-stop and feedback ids.
 * Phase 1 shipped the Runeblade; Phase 2 adds the Arcane Staff. The rest arrive in Phase 9.
 */

import { Element, type ElementId } from './elements';
import { MANA_BURST, type SpellDef } from './spells';

export type HitStopKind = 'light' | 'heavy';

export interface ArcShape {
  readonly kind: 'arc';
  /** Reach from the attacker's centre, in world units. */
  readonly radius: number;
  /** Half the swing angle, in degrees (110-degree arcs have 55). */
  readonly halfAngleDeg: number;
}

/** A projectile fired when the attack's active frames start (staff bolts, arrows). */
export interface BoltShape {
  readonly kind: 'bolt';
  readonly speed: number;
  readonly radius: number;
  readonly range: number;
}

export type HitShape = ArcShape | BoltShape;

export interface AttackDef {
  readonly id: number;
  /** Wind-up ticks before the hitbox is live. */
  readonly startup: number;
  /** Ticks the hitbox is live. */
  readonly active: number;
  /** Ticks after the hitbox; dash and the next combo step can cancel them. */
  readonly recovery: number;
  readonly shape: HitShape;
  readonly element: ElementId;
  readonly damage: number;
  /** Knockback speed given to the target, units/s. */
  readonly knockback: number;
  readonly poiseDamage: number;
  readonly hitStop: HitStopKind;
  /** Combo finishers and other heavy hits: bigger feedback, can break poise. */
  readonly heavy: boolean;
  /** Forward speed given to the attacker when the hitbox comes out, units/s. */
  readonly lunge: number;
  /** Share of normal move speed the attacker keeps while attacking. */
  readonly moveScale: number;
  /** Feedback ids, resolved by render and audio. */
  readonly sfx: 'swing' | 'swingHeavy' | 'staffBolt';
  readonly impactSfx: 'hit' | 'hitHeavy' | 'boltHit';
}

export interface WeaponDef {
  readonly id: string;
  /** i18n key of the weapon name. */
  readonly nameKey: string;
  readonly combo: readonly AttackDef[];
  /** Weapon skill (right mouse, LT), or null when the weapon has none yet. */
  readonly skill: SpellDef | null;
  /** Holding Attack keeps attacking (staff, bow). */
  readonly autoRepeat: boolean;
  /** Holding Skill guards; the first moment of a guard parries (Runeblade). */
  readonly guard?: boolean;
}

export const RUNEBLADE: WeaponDef = {
  id: 'runeblade',
  nameKey: 'weapon.runeblade',
  // Its skill is Guard: hold to block from the front; guard just in time to parry.
  skill: null,
  guard: true,
  autoRepeat: false,
  combo: [
    {
      id: 1,
      startup: 5,
      active: 4,
      recovery: 13,
      shape: { kind: 'arc', radius: 96, halfAngleDeg: 55 },
      element: Element.Physical,
      damage: 14,
      knockback: 140,
      poiseDamage: 8,
      hitStop: 'light',
      heavy: false,
      lunge: 210,
      moveScale: 0.3,
      sfx: 'swing',
      impactSfx: 'hit',
    },
    {
      id: 2,
      startup: 5,
      active: 4,
      recovery: 13,
      shape: { kind: 'arc', radius: 96, halfAngleDeg: 55 },
      element: Element.Physical,
      damage: 14,
      knockback: 140,
      poiseDamage: 8,
      hitStop: 'light',
      heavy: false,
      lunge: 210,
      moveScale: 0.3,
      sfx: 'swing',
      impactSfx: 'hit',
    },
    {
      id: 3,
      startup: 5,
      active: 4,
      recovery: 13,
      shape: { kind: 'arc', radius: 100, halfAngleDeg: 60 },
      element: Element.Physical,
      damage: 15,
      knockback: 160,
      poiseDamage: 9,
      hitStop: 'light',
      heavy: false,
      lunge: 230,
      moveScale: 0.3,
      sfx: 'swing',
      impactSfx: 'hit',
    },
    {
      id: 4,
      startup: 9,
      active: 5,
      recovery: 22,
      shape: { kind: 'arc', radius: 108, halfAngleDeg: 60 },
      element: Element.Physical,
      damage: 24,
      knockback: 720,
      poiseDamage: 18,
      hitStop: 'heavy',
      heavy: true,
      lunge: 320,
      moveScale: 0.15,
      sfx: 'swingHeavy',
      impactSfx: 'hitHeavy',
    },
  ],
};

/** Arcane Staff (SPEC §5.1): rapid magic bolts, 7 damage each; skill Mana Burst. */
export const ARCANE_STAFF: WeaponDef = {
  id: 'arcaneStaff',
  nameKey: 'weapon.arcaneStaff',
  skill: MANA_BURST,
  autoRepeat: true,
  combo: [
    {
      id: 10,
      startup: 4,
      active: 1,
      recovery: 9,
      shape: { kind: 'bolt', speed: 900, radius: 10, range: 680 },
      element: Element.Arcane,
      damage: 7,
      knockback: 70,
      poiseDamage: 3,
      hitStop: 'light',
      heavy: false,
      lunge: 0,
      moveScale: 0.6,
      sfx: 'staffBolt',
      impactSfx: 'boltHit',
    },
  ],
};

export const WEAPONS: readonly WeaponDef[] = [RUNEBLADE, ARCANE_STAFF];
