/**
 * Collision: a spatial hash grid for the broad phase (128-unit cells, SPEC §14.2 invariant 6) and
 * exact narrow-phase shape tests. Deterministic: only + - * / sqrt and core/dmath.
 */

import { angleDelta, atan2Angle } from '../core/dmath';
import type { ActorStore } from './actors';

export const CELL_SIZE = 128;

export class SpatialHash {
  private readonly cols: number;
  private readonly rows: number;
  private readonly originX: number;
  private readonly originY: number;
  private readonly head: Int32Array;
  private readonly next: Int32Array;

  /** Covers the rectangle (minX, minY)-(maxX, maxY); positions outside clamp to the edge cells. */
  constructor(minX: number, minY: number, maxX: number, maxY: number, capacity: number) {
    this.originX = minX;
    this.originY = minY;
    this.cols = Math.max(1, Math.ceil((maxX - minX) / CELL_SIZE));
    this.rows = Math.max(1, Math.ceil((maxY - minY) / CELL_SIZE));
    this.head = new Int32Array(this.cols * this.rows);
    this.next = new Int32Array(capacity);
  }

  private col(x: number): number {
    const c = Math.floor((x - this.originX) / CELL_SIZE);
    return c < 0 ? 0 : c >= this.cols ? this.cols - 1 : c;
  }

  private row(y: number): number {
    const r = Math.floor((y - this.originY) / CELL_SIZE);
    return r < 0 ? 0 : r >= this.rows ? this.rows - 1 : r;
  }

  /** Re-inserts every living actor. */
  rebuild(a: ActorStore): void {
    this.head.fill(-1);
    for (let i = 0; i < a.highWater; i++) {
      if (a.alive[i] !== 1) continue;
      const cell = this.row(a.y[i]) * this.cols + this.col(a.x[i]);
      this.next[i] = this.head[cell];
      this.head[cell] = i;
    }
  }

  /**
   * Writes into `out` the actors whose cells touch the circle (x, y, r), including those beyond r:
   * callers run the exact test. Returns how many were written. Pads the circle by `pad` units so
   * targets whose own radius reaches in are found.
   */
  query(x: number, y: number, r: number, pad: number, out: Int32Array): number {
    const reach = r + pad;
    const c0 = this.col(x - reach);
    const c1 = this.col(x + reach);
    const r0 = this.row(y - reach);
    const r1 = this.row(y + reach);
    let n = 0;
    for (let row = r0; row <= r1; row++) {
      for (let col = c0; col <= c1; col++) {
        for (let i = this.head[row * this.cols + col]; i !== -1; i = this.next[i]) {
          if (n < out.length) out[n++] = i;
        }
      }
    }
    return n;
  }
}

/**
 * Does a swing arc hit a circle? The arc starts at (ox, oy), points along `aim` (angle units),
 * reaches `radius` and spans `halfAngle` angle units to each side. The target circle counts as hit
 * if any part of it is inside the sector.
 */
export function arcHitsCircle(
  ox: number,
  oy: number,
  aim: number,
  radius: number,
  halfAngle: number,
  tx: number,
  ty: number,
  tr: number,
): boolean {
  const dx = tx - ox;
  const dy = ty - oy;
  const d2 = dx * dx + dy * dy;
  const reach = radius + tr;
  if (d2 > reach * reach) return false;
  if (d2 <= tr * tr) return true;
  const toward = atan2Angle(dy, dx);
  const off = Math.abs(angleDelta(aim, toward));
  // The target's angular half-width seen from the origin widens the arc.
  const widen = atan2Angle(tr, Math.sqrt(d2 - tr * tr));
  return off <= halfAngle + widen;
}

/** Do two circles overlap? */
export function circlesOverlap(
  ax: number,
  ay: number,
  ar: number,
  bx: number,
  by: number,
  br: number,
): boolean {
  const dx = bx - ax;
  const dy = by - ay;
  const r = ar + br;
  return dx * dx + dy * dy < r * r;
}
