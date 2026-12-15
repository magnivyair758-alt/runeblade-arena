/**
 * Ground zones: oil puddles, grass and vines, steam clouds (SPEC §4.5, §4.6). Arena props become
 * zones at match start; reactions add steam. Struct of arrays, fixed capacity.
 */

export const ZoneKind = {
  None: 0,
  /** Makes actors standing in it Oiled; fire ignites it (Ignition blast). */
  Oil: 1,
  /** Grass and vines; fire sets it burning and the fire spreads (Wildfire). */
  Grass: 2,
  /** Blocks vision and burns 2 per second (Steam burst). */
  Steam: 3,
  /** Lava cracks and pools: Burning to whoever stands in them. */
  Lava: 4,
  /** A marked spot that bursts when its life runs out (Hexer curses, meteors, lava to come). */
  Mark: 5,
  /** An expanding shockwave ring (Cinderhulk slams). */
  Ring: 6,
  /** Frost left by a dash (boon): chills enemies standing in it. */
  Frost: 7,
} as const;

/** What a Mark does when it bursts (ZoneStore.variant). */
export const MarkKind = {
  Hex: 0,
  Meteor: 1,
  LavaPool: 2,
} as const;

export type ZoneKindId = (typeof ZoneKind)[keyof typeof ZoneKind];

/** Life cycle of oil and grass. */
export const ZoneState = {
  Ready: 0,
  Burning: 1,
  /** Burnt or used up; grows back in Training after a while. */
  Spent: 2,
} as const;

export class ZoneStore {
  readonly capacity: number;
  highWater = 0;
  readonly alive: Uint8Array;
  readonly kind: Uint8Array;
  readonly state: Uint8Array;
  readonly x: Float64Array;
  readonly y: Float64Array;
  readonly radius: Float64Array;
  /** Ticks in the current state. */
  readonly timer: Uint16Array;
  /** Ticks until a timed zone (steam) ends; 0 for permanent props. */
  readonly life: Uint16Array;
  /** Actor that created or lit it, for credit (-1 for nobody). */
  readonly source: Int16Array;
  /** Mark kind, or other per-kind detail. */
  readonly variant: Uint8Array;
  /** Rings: actors already struck (4 words per zone). */
  readonly hitMask: Uint32Array;

  constructor(capacity: number) {
    this.capacity = capacity;
    this.alive = new Uint8Array(capacity);
    this.kind = new Uint8Array(capacity);
    this.state = new Uint8Array(capacity);
    this.x = new Float64Array(capacity);
    this.y = new Float64Array(capacity);
    this.radius = new Float64Array(capacity);
    this.timer = new Uint16Array(capacity);
    this.life = new Uint16Array(capacity);
    this.source = new Int16Array(capacity);
    this.variant = new Uint8Array(capacity);
    this.hitMask = new Uint32Array(capacity * 4);
  }

  /** Marks `target` as struck by zone z; false if it already was. */
  markHit(z: number, target: number): boolean {
    const word = z * 4 + (target >>> 5);
    const bit = 1 << (target & 31);
    if ((this.hitMask[word] & bit) !== 0) return false;
    this.hitMask[word] |= bit;
    return true;
  }

  spawn(
    kind: ZoneKindId,
    x: number,
    y: number,
    radius: number,
    life: number,
    source: number,
  ): number {
    for (let i = 0; i < this.capacity; i++) {
      if (this.alive[i] === 1) continue;
      this.alive[i] = 1;
      this.kind[i] = kind;
      this.state[i] = ZoneState.Ready;
      this.x[i] = x;
      this.y[i] = y;
      this.radius[i] = radius;
      this.timer[i] = 0;
      this.life[i] = life;
      this.source[i] = source;
      this.variant[i] = 0;
      this.hitMask.fill(0, i * 4, i * 4 + 4);
      if (i >= this.highWater) this.highWater = i + 1;
      return i;
    }
    return -1;
  }

  setState(i: number, state: number, source: number): void {
    this.state[i] = state;
    this.timer[i] = 0;
    this.source[i] = source;
  }

  byteViews(): readonly Uint8Array[] {
    return [
      this.alive,
      this.kind,
      this.state,
      this.x,
      this.y,
      this.radius,
      this.timer,
      this.life,
      this.source,
      this.variant,
      this.hitMask,
    ].map((a) => new Uint8Array(a.buffer, a.byteOffset, a.byteLength));
  }
}
