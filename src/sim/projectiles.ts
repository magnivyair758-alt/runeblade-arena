/**
 * Projectile storage as a struct of arrays (SPEC §4.4: projectiles are circles; waves are wide
 * fronts). Fixed capacity, no allocation while a match runs.
 */

import type { ElementId } from '../content/elements';

/** 32-bit words per projectile in its "already hit" mask (piercing waves hit each target once). */
const MASK_WORDS = 4;

export const ProjectileFlag = {
  /** Keeps flying after a hit (waves). */
  Pierce: 1,
  /** A wide front: collides as a segment of halfWidth across its velocity. */
  Wave: 2,
} as const;

export interface ProjectileSpawn {
  readonly kind: number;
  readonly owner: number;
  readonly team: number;
  readonly element: ElementId;
  readonly x: number;
  readonly y: number;
  readonly vx: number;
  readonly vy: number;
  readonly radius: number;
  readonly life: number;
  readonly damage: number;
  readonly knockback: number;
  readonly explodeRadius: number;
  readonly stacks: number;
  readonly halfWidth: number;
  readonly flags: number;
}

export class ProjectileStore {
  readonly capacity: number;
  highWater = 0;
  readonly alive: Uint8Array;
  /** Spell id, or 0 for weapon bolts (see `attack`). */
  readonly kind: Uint8Array;
  readonly owner: Int16Array;
  readonly team: Uint8Array;
  readonly element: Uint8Array;
  readonly generation: Uint16Array;
  readonly x: Float64Array;
  readonly y: Float64Array;
  readonly vx: Float64Array;
  readonly vy: Float64Array;
  readonly radius: Float64Array;
  /** Ticks left before it ends (and explodes, if it explodes). */
  readonly life: Uint16Array;
  readonly age: Uint16Array;
  readonly damage: Float64Array;
  readonly knockback: Float64Array;
  readonly explodeRadius: Float64Array;
  readonly stacks: Uint8Array;
  readonly halfWidth: Float64Array;
  readonly flags: Uint8Array;
  readonly hitMask: Uint32Array;

  constructor(capacity: number) {
    this.capacity = capacity;
    this.alive = new Uint8Array(capacity);
    this.kind = new Uint8Array(capacity);
    this.owner = new Int16Array(capacity);
    this.team = new Uint8Array(capacity);
    this.element = new Uint8Array(capacity);
    this.generation = new Uint16Array(capacity);
    this.x = new Float64Array(capacity);
    this.y = new Float64Array(capacity);
    this.vx = new Float64Array(capacity);
    this.vy = new Float64Array(capacity);
    this.radius = new Float64Array(capacity);
    this.life = new Uint16Array(capacity);
    this.age = new Uint16Array(capacity);
    this.damage = new Float64Array(capacity);
    this.knockback = new Float64Array(capacity);
    this.explodeRadius = new Float64Array(capacity);
    this.stacks = new Uint8Array(capacity);
    this.halfWidth = new Float64Array(capacity);
    this.flags = new Uint8Array(capacity);
    this.hitMask = new Uint32Array(capacity * MASK_WORDS);
  }

  /** Takes the first free slot; returns its index or -1 when full (the shot is dropped). */
  spawn(p: ProjectileSpawn): number {
    for (let i = 0; i < this.capacity; i++) {
      if (this.alive[i] === 1) continue;
      this.alive[i] = 1;
      this.kind[i] = p.kind;
      this.owner[i] = p.owner;
      this.team[i] = p.team;
      this.element[i] = p.element;
      this.generation[i] = (this.generation[i] + 1) & 0xffff;
      this.x[i] = p.x;
      this.y[i] = p.y;
      this.vx[i] = p.vx;
      this.vy[i] = p.vy;
      this.radius[i] = p.radius;
      this.life[i] = p.life;
      this.age[i] = 0;
      this.damage[i] = p.damage;
      this.knockback[i] = p.knockback;
      this.explodeRadius[i] = p.explodeRadius;
      this.stacks[i] = p.stacks;
      this.halfWidth[i] = p.halfWidth;
      this.flags[i] = p.flags;
      this.hitMask.fill(0, i * MASK_WORDS, i * MASK_WORDS + MASK_WORDS);
      if (i >= this.highWater) this.highWater = i + 1;
      return i;
    }
    return -1;
  }

  despawn(i: number): void {
    this.alive[i] = 0;
  }

  /** Marks `target` as hit by projectile `p`; false if it already was. */
  markHit(p: number, target: number): boolean {
    const word = p * MASK_WORDS + (target >>> 5);
    const bit = 1 << (target & 31);
    if ((this.hitMask[word] & bit) !== 0) return false;
    this.hitMask[word] |= bit;
    return true;
  }

  byteViews(): readonly Uint8Array[] {
    return [
      this.alive,
      this.kind,
      this.owner,
      this.team,
      this.element,
      this.generation,
      this.x,
      this.y,
      this.vx,
      this.vy,
      this.radius,
      this.life,
      this.age,
      this.damage,
      this.knockback,
      this.explodeRadius,
      this.stacks,
      this.halfWidth,
      this.flags,
      this.hitMask,
    ].map((a) => new Uint8Array(a.buffer, a.byteOffset, a.byteLength));
  }
}
