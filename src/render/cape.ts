/**
 * A cape on a 6-point verlet chain (SPEC §7.3): pinned at the neck, pulled down by gravity, it
 * trails behind movement and sways a little in the forge's hot air. Drawn as a MeshRope whose
 * points are updated in place (nothing is allocated per frame).
 */

import { MeshRope, Point, type Container, type Texture } from 'pixi.js';

const POINTS = 6;
const SEGMENT = 6.2;
const GRAVITY = 700;
const DAMPING = 0.86;
const ITERATIONS = 3;

export class Cape {
  readonly rope: MeshRope;
  private readonly points: Point[];
  private readonly prevX = new Float32Array(POINTS);
  private readonly prevY = new Float32Array(POINTS);
  private placed = false;

  constructor(texture: Texture, tint: number, layer: Container) {
    this.points = Array.from({ length: POINTS }, (_, k) => new Point(0, k * SEGMENT));
    this.rope = new MeshRope({ texture, points: this.points, width: 25 });
    this.rope.tint = tint;
    layer.addChild(this.rope);
  }

  /** Steps the chain with the neck at (x, y); `windS` is the time used for the sway. */
  update(x: number, y: number, dtS: number, timeS: number, zIndex: number): void {
    const pts = this.points;
    if (!this.placed) {
      this.placed = true;
      for (let k = 0; k < POINTS; k++) {
        pts[k].set(x, y + k * SEGMENT);
        this.prevX[k] = x;
        this.prevY[k] = y + k * SEGMENT;
      }
    }
    const dt = Math.min(dtS, 1 / 30);
    const sway = Math.sin(timeS * 1.7) * 14;
    pts[0].set(x, y);
    for (let k = 1; k < POINTS; k++) {
      const p = pts[k];
      const vx = (p.x - this.prevX[k]) * DAMPING;
      const vy = (p.y - this.prevY[k]) * DAMPING;
      this.prevX[k] = p.x;
      this.prevY[k] = p.y;
      p.x += vx + sway * dt * dt * k;
      p.y += vy + GRAVITY * dt * dt;
    }
    for (let it = 0; it < ITERATIONS; it++) {
      for (let k = 1; k < POINTS; k++) {
        const a = pts[k - 1];
        const b = pts[k];
        const dx = b.x - a.x;
        const dy = b.y - a.y;
        const d = Math.sqrt(dx * dx + dy * dy) || 1;
        const push = (d - SEGMENT) / d;
        // The pinned neck never moves; other links share the correction.
        if (k === 1) {
          b.x -= dx * push;
          b.y -= dy * push;
        } else {
          a.x += dx * push * 0.5;
          a.y += dy * push * 0.5;
          b.x -= dx * push * 0.5;
          b.y -= dy * push * 0.5;
        }
      }
    }
    this.rope.zIndex = zIndex;
  }

  set visible(v: boolean) {
    this.rope.visible = v;
  }

  destroy(): void {
    this.rope.destroy();
  }
}
