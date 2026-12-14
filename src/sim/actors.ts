/**
 * Actor storage as a struct of arrays (see docs/ARCHITECTURE.md, "Entity storage").
 *
 * Every combat actor (fighters now; enemies and bosses later) is an index into these typed arrays.
 * Typed arrays make the state trivial to hash, snapshot, copy for prediction and encode for the
 * network, and they never allocate while a match runs.
 */

export const ActorKind = {
  None: 0,
  Fighter: 1,
} as const;

export type ActorKindId = (typeof ActorKind)[keyof typeof ActorKind];

export class ActorStore {
  readonly capacity: number;
  /** One past the highest index ever used; loops stop here. */
  highWater = 0;

  readonly alive: Uint8Array;
  readonly kind: Uint8Array;
  readonly team: Uint8Array;
  /** Increments every time a slot is reused, so presentation can tell a new actor from an old one. */
  readonly generation: Uint16Array;
  readonly x: Float64Array;
  readonly y: Float64Array;
  readonly vx: Float64Array;
  readonly vy: Float64Array;
  readonly radius: Float64Array;
  /** Facing and aim, uint16 angle units. */
  readonly aim: Uint16Array;

  constructor(capacity: number) {
    this.capacity = capacity;
    this.alive = new Uint8Array(capacity);
    this.kind = new Uint8Array(capacity);
    this.team = new Uint8Array(capacity);
    this.generation = new Uint16Array(capacity);
    this.x = new Float64Array(capacity);
    this.y = new Float64Array(capacity);
    this.vx = new Float64Array(capacity);
    this.vy = new Float64Array(capacity);
    this.radius = new Float64Array(capacity);
    this.aim = new Uint16Array(capacity);
  }

  /** Takes the first free slot; returns its index, or -1 when the store is full. */
  spawn(kind: ActorKindId, team: number, x: number, y: number, radius: number): number {
    for (let i = 0; i < this.capacity; i++) {
      if (this.alive[i] === 1) continue;
      this.alive[i] = 1;
      this.kind[i] = kind;
      this.team[i] = team;
      this.generation[i] = (this.generation[i] + 1) & 0xffff;
      this.x[i] = x;
      this.y[i] = y;
      this.vx[i] = 0;
      this.vy[i] = 0;
      this.radius[i] = radius;
      this.aim[i] = 0;
      if (i >= this.highWater) this.highWater = i + 1;
      return i;
    }
    return -1;
  }

  /** Frees a slot. Its data stays until the slot is reused. */
  despawn(index: number): void {
    this.alive[index] = 0;
    this.kind[index] = ActorKind.None;
  }

  /** Byte views over every array, in a fixed order, for hashing and snapshots. */
  byteViews(): readonly Uint8Array[] {
    return [
      this.alive,
      this.kind,
      this.team,
      this.generation,
      this.x,
      this.y,
      this.vx,
      this.vy,
      this.radius,
      this.aim,
    ].map((a) => new Uint8Array(a.buffer, a.byteOffset, a.byteLength));
  }
}
