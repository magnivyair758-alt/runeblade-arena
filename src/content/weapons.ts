/**
 * Weapon and attack data (SPEC §4.4, §5.1). Every attack is data: frame timings in 60 Hz ticks,
 * hitbox shape, damage, knockback, poise damage, hit-stop and feedback ids.
 * Phase 1 ships the Runeblade's 3-hit combo; the other weapons arrive in Phases 2 and 9.
 */

export type HitStopKind = 'light' | 'heavy';

export interface ArcShape {
  readonly kind: 'arc';
  /** Reach from the attacker's centre, in world units. */
  readonly radius: number;
  /** Half the swing angle, in degrees (110-degree arcs have 55). */
  readonly halfAngleDeg: number;
}

export type HitShape = ArcShape;

export interface AttackDef {
  readonly id: number;
  /** Wind-up ticks before the hitbox is live. */
  readonly startup: number;
  /** Ticks the hitbox is live. */
  readonly active: number;
  /** Ticks after the hitbox; dash and the next combo step can cancel them. */
  readonly recovery: number;
  readonly shape: HitShape;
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
  readonly sfx: 'swing' | 'swingHeavy';
  readonly impactSfx: 'hit' | 'hitHeavy';
}

export interface WeaponDef {
  readonly id: string;
  /** i18n key of the weapon name. */
  readonly nameKey: string;
  readonly combo: readonly AttackDef[];
}

export const RUNEBLADE: WeaponDef = {
  id: 'runeblade',
  nameKey: 'weapon.runeblade',
  combo: [
    {
      id: 1,
      startup: 5,
      active: 4,
      recovery: 13,
      shape: { kind: 'arc', radius: 96, halfAngleDeg: 55 },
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
      startup: 9,
      active: 5,
      recovery: 22,
      shape: { kind: 'arc', radius: 108, halfAngleDeg: 60 },
      damage: 24,
      knockback: 420,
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
