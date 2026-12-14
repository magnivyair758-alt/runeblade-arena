/**
 * Render interpolation between the last two simulation states (SPEC §14.2 invariant 2).
 * Before each tick the presentation copies actor positions here; drawing then blends the previous
 * and current positions by the loop's alpha. Copies use TypedArray.set: no allocation.
 */

import type { ActorStore } from '../sim/actors';

export class InterpolationBuffer {
  readonly prevX: Float64Array;
  readonly prevY: Float64Array;
  private readonly generation: Uint16Array;

  constructor(capacity: number) {
    this.prevX = new Float64Array(capacity);
    this.prevY = new Float64Array(capacity);
    this.generation = new Uint16Array(capacity);
  }

  /** Remembers the current positions as "previous"; call right before stepping the world. */
  capture(actors: ActorStore): void {
    this.prevX.set(actors.x);
    this.prevY.set(actors.y);
    this.generation.set(actors.generation);
  }

  /** Interpolated x of actor i. Actors spawned since the last capture are drawn where they are. */
  x(actors: ActorStore, i: number, alpha: number): number {
    if (this.generation[i] !== actors.generation[i]) return actors.x[i];
    return this.prevX[i] + (actors.x[i] - this.prevX[i]) * alpha;
  }

  /** Interpolated y of actor i. */
  y(actors: ActorStore, i: number, alpha: number): number {
    if (this.generation[i] !== actors.generation[i]) return actors.y[i];
    return this.prevY[i] + (actors.y[i] - this.prevY[i]) * alpha;
  }
}
