/**
 * Navigation on a coarse grid (SPEC §6.5): blocked cells from the arena's solid blocks, line of
 * sight, A* for single walkers and a multi-source flow field for swarms and chasers. Typed arrays
 * only; deterministic tie-breaking; no allocation per query.
 */

import { length2 } from '../core/dmath';
import type { ArenaDef } from '../content/arenas';

export const NAV_CELL = 80;
/** Cost scale so costs stay integers in the heap. */
const STEP = 10;
const STEP_DIAGONAL = 14;
const UNREACHED = 0xffff;

/** Neighbour offsets: 4 straight, then 4 diagonal. */
const DX = [1, -1, 0, 0, 1, 1, -1, -1];
const DY = [0, 0, 1, -1, 1, -1, 1, -1];

export class NavGrid {
  cols = 0;
  rows = 0;
  /** 1 where a walker's centre may not go (blocks inflated by a walker radius). */
  blocked = new Uint8Array(0);
  /** 1 where the block itself is (for line of sight). */
  solid = new Uint8Array(0);
  /** Flow field: steps to the nearest target, UNREACHED where none. */
  flow = new Uint16Array(0);
  private gScore = new Uint32Array(0);
  private parent = new Int32Array(0);
  private closed = new Uint32Array(0);
  private stamp = 0;
  private heap = new Int32Array(0);
  private heapKey = new Uint32Array(0);
  private heapSize = 0;
  private queue = new Int32Array(0);
  private goalCol = 0;
  private goalRow = 0;

  /** Octile distance to the current A* goal, in STEP units. */
  private heuristic(cell: number): number {
    const dx = Math.abs((cell % this.cols) - this.goalCol);
    const dy = Math.abs(Math.floor(cell / this.cols) - this.goalRow);
    return STEP * (dx + dy) + (STEP_DIAGONAL - 2 * STEP) * Math.min(dx, dy);
  }

  /** Rebuilds the grid for an arena; `inflate` is the walker radius kept clear of blocks. */
  build(arena: ArenaDef, inflate: number): void {
    this.cols = Math.ceil(arena.width / NAV_CELL);
    this.rows = Math.ceil(arena.height / NAV_CELL);
    const n = this.cols * this.rows;
    if (this.blocked.length !== n) {
      this.blocked = new Uint8Array(n);
      this.solid = new Uint8Array(n);
      this.flow = new Uint16Array(n);
      this.gScore = new Uint32Array(n);
      this.parent = new Int32Array(n);
      this.closed = new Uint32Array(n);
      this.heap = new Int32Array(n * 8);
      this.heapKey = new Uint32Array(n * 8);
      this.queue = new Int32Array(n);
    }
    this.blocked.fill(0);
    this.solid.fill(0);
    for (let row = 0; row < this.rows; row++) {
      for (let col = 0; col < this.cols; col++) {
        const cx = (col + 0.5) * NAV_CELL;
        const cy = (row + 0.5) * NAV_CELL;
        for (const b of arena.blocks) {
          const nx = Math.max(b.x, Math.min(cx, b.x + b.w));
          const ny = Math.max(b.y, Math.min(cy, b.y + b.h));
          const d2 = (cx - nx) ** 2 + (cy - ny) ** 2;
          if (d2 <= (inflate + NAV_CELL * 0.35) ** 2) this.blocked[row * this.cols + col] = 1;
          if (d2 === 0) this.solid[row * this.cols + col] = 1;
        }
      }
    }
  }

  cellOf(x: number, y: number): number {
    const col = Math.max(0, Math.min(this.cols - 1, Math.floor(x / NAV_CELL)));
    const row = Math.max(0, Math.min(this.rows - 1, Math.floor(y / NAV_CELL)));
    return row * this.cols + col;
  }

  centerX(cell: number): number {
    return ((cell % this.cols) + 0.5) * NAV_CELL;
  }

  centerY(cell: number): number {
    return (Math.floor(cell / this.cols) + 0.5) * NAV_CELL;
  }

  /** True when nothing solid lies on the straight line between the two points. */
  lineOfSight(x1: number, y1: number, x2: number, y2: number, walkers = false): boolean {
    const grid = walkers ? this.blocked : this.solid;
    const len = length2(x2 - x1, y2 - y1);
    const steps = Math.max(1, Math.ceil(len / (NAV_CELL * 0.4)));
    for (let s = 1; s < steps; s++) {
      const t = s / steps;
      if (grid[this.cellOf(x1 + (x2 - x1) * t, y1 + (y2 - y1) * t)] === 1) return false;
    }
    return true;
  }

  private canStep(cell: number, k: number): number {
    const col = cell % this.cols;
    const row = Math.floor(cell / this.cols);
    const nc = col + DX[k];
    const nr = row + DY[k];
    if (nc < 0 || nr < 0 || nc >= this.cols || nr >= this.rows) return -1;
    const next = nr * this.cols + nc;
    if (this.blocked[next] === 1) return -1;
    // No corner cutting past a block.
    if (
      k >= 4 &&
      (this.blocked[row * this.cols + nc] === 1 || this.blocked[nr * this.cols + col] === 1)
    )
      return -1;
    return next;
  }

  private push(cell: number, key: number): void {
    let i = this.heapSize++;
    this.heap[i] = cell;
    this.heapKey[i] = key;
    while (i > 0) {
      const p = (i - 1) >> 1;
      if (
        this.heapKey[p] < this.heapKey[i] ||
        (this.heapKey[p] === this.heapKey[i] && this.heap[p] <= this.heap[i])
      )
        break;
      this.swap(i, p);
      i = p;
    }
  }

  private pop(): number {
    const top = this.heap[0];
    this.heapSize--;
    this.heap[0] = this.heap[this.heapSize];
    this.heapKey[0] = this.heapKey[this.heapSize];
    let i = 0;
    for (;;) {
      const l = i * 2 + 1;
      const r = l + 1;
      let m = i;
      if (l < this.heapSize && this.less(l, m)) m = l;
      if (r < this.heapSize && this.less(r, m)) m = r;
      if (m === i) break;
      this.swap(i, m);
      i = m;
    }
    return top;
  }

  private less(a: number, b: number): boolean {
    return (
      this.heapKey[a] < this.heapKey[b] ||
      (this.heapKey[a] === this.heapKey[b] && this.heap[a] < this.heap[b])
    );
  }

  private swap(a: number, b: number): void {
    const c = this.heap[a];
    this.heap[a] = this.heap[b];
    this.heap[b] = c;
    const k = this.heapKey[a];
    this.heapKey[a] = this.heapKey[b];
    this.heapKey[b] = k;
  }

  /** Nearest open cell to a point (the point itself if open). */
  private openNear(cell: number): number {
    if (this.blocked[cell] === 0) return cell;
    for (let k = 0; k < 8; k++) {
      const n = this.canStepRaw(cell, k);
      if (n >= 0 && this.blocked[n] === 0) return n;
    }
    return cell;
  }

  private canStepRaw(cell: number, k: number): number {
    const nc = (cell % this.cols) + DX[k];
    const nr = Math.floor(cell / this.cols) + DY[k];
    return nc < 0 || nr < 0 || nc >= this.cols || nr >= this.rows ? -1 : nr * this.cols + nc;
  }

  /**
   * A* from (sx, sy) to (tx, ty). Writes the first waypoint worth walking to (the furthest cell
   * centre on the path still in straight sight) into `out`; returns false when unreachable.
   */
  firstWaypoint(
    sx: number,
    sy: number,
    tx: number,
    ty: number,
    out: { x: number; y: number },
  ): boolean {
    const start = this.openNear(this.cellOf(sx, sy));
    const goal = this.openNear(this.cellOf(tx, ty));
    if (start === goal) {
      out.x = tx;
      out.y = ty;
      return true;
    }
    this.stamp++;
    this.heapSize = 0;
    this.gScore[start] = 0;
    this.parent[start] = -1;
    this.goalCol = goal % this.cols;
    this.goalRow = Math.floor(goal / this.cols);
    this.closed[start] = this.stamp;
    // closed[] doubles as "seen this search": gScore is valid only where closed === stamp or stamp + 1.
    this.push(start, this.heuristic(start));
    const seen = this.stamp;
    this.stamp++;
    const done = this.stamp;
    let found = false;
    while (this.heapSize > 0) {
      const cell = this.pop();
      if (this.closed[cell] === done) continue;
      this.closed[cell] = done;
      if (cell === goal) {
        found = true;
        break;
      }
      for (let k = 0; k < 8; k++) {
        const next = this.canStep(cell, k);
        if (next < 0 || this.closed[next] === done) continue;
        const g = this.gScore[cell] + (k < 4 ? STEP : STEP_DIAGONAL);
        if (this.closed[next] === seen && g >= this.gScore[next]) continue;
        this.closed[next] = seen;
        this.gScore[next] = g;
        this.parent[next] = cell;
        this.push(next, g + this.heuristic(next));
      }
    }
    if (!found) return false;
    // Walk back from the goal; keep the furthest cell still in straight sight of the start.
    let cell = goal;
    let pick = goal;
    while (cell !== -1 && cell !== start) {
      if (this.lineOfSight(sx, sy, this.centerX(cell), this.centerY(cell), true)) pick = cell;
      cell = this.parent[cell];
    }
    out.x = pick === goal ? tx : this.centerX(pick);
    out.y = pick === goal ? ty : this.centerY(pick);
    return true;
  }

  /** Builds the flow field toward the given target points (breadth-first, 8-way). */
  buildFlow(xs: Float64Array, ys: Float64Array, count: number): void {
    this.flow.fill(UNREACHED);
    let head = 0;
    let tail = 0;
    for (let k = 0; k < count; k++) {
      const c = this.openNear(this.cellOf(xs[k], ys[k]));
      if (this.flow[c] === 0) continue;
      this.flow[c] = 0;
      this.queue[tail++] = c;
    }
    while (head < tail) {
      const cell = this.queue[head++];
      const d = this.flow[cell] + 1;
      for (let k = 0; k < 8; k++) {
        const next = this.canStep(cell, k);
        if (next < 0 || this.flow[next] <= d) continue;
        this.flow[next] = d;
        this.queue[tail++] = next;
      }
    }
  }

  /**
   * Direction (unit vector into `out`) down the flow field from (x, y); false at a target cell or
   * where the field does not reach.
   */
  flowDirection(x: number, y: number, out: { x: number; y: number }): boolean {
    const cell = this.cellOf(x, y);
    let best = this.flow[cell];
    let pick = -1;
    for (let k = 0; k < 8; k++) {
      const next = this.canStep(cell, k);
      if (next < 0 || this.flow[next] >= best) continue;
      best = this.flow[next];
      pick = next;
    }
    if (pick < 0) return false;
    const dx = this.centerX(pick) - x;
    const dy = this.centerY(pick) - y;
    const len = length2(dx, dy) || 1;
    out.x = dx / len;
    out.y = dy / len;
    return true;
  }
}
