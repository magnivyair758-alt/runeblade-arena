/**
 * Lightning bolts (SPEC §8.1): midpoint-displacement paths with 1-3 branches, regenerated every
 * 33 ms, drawn as a wide glow line, a coloured line and a bright core. Pooled Graphics.
 */

import { Graphics, type Container } from 'pixi.js';
import { ELEMENT_COLORS } from '../config/colors';
import { Rng } from '../core/rng';

const LIFE_S = 0.26;
const REGEN_S = 0.033;
const DEPTH = 5;
const MAIN_POINTS = (1 << DEPTH) + 1;
const BRANCH_POINTS = (1 << 3) + 1;
const MAX_BRANCHES = 3;

interface Bolt {
  readonly g: Graphics;
  x1: number;
  y1: number;
  x2: number;
  y2: number;
  age: number;
  regen: number;
  branches: number;
  readonly main: Float32Array;
  readonly branch: Float32Array;
}

export class Lightning {
  private readonly bolts: Bolt[] = [];
  private readonly rng = new Rng(0xb017);

  constructor(layer: Container, count = 12) {
    for (let k = 0; k < count; k++) {
      const g = new Graphics();
      g.blendMode = 'add';
      g.visible = false;
      layer.addChild(g);
      this.bolts.push({
        g,
        x1: 0,
        y1: 0,
        x2: 0,
        y2: 0,
        age: LIFE_S,
        regen: 0,
        branches: 0,
        main: new Float32Array(MAIN_POINTS * 2),
        branch: new Float32Array(MAX_BRANCHES * BRANCH_POINTS * 2),
      });
    }
  }

  /** A bolt from (x1, y1) to (x2, y2), in world units. */
  strike(x1: number, y1: number, x2: number, y2: number): void {
    let pick = this.bolts[0];
    for (const b of this.bolts) {
      if (b.age >= LIFE_S) {
        pick = b;
        break;
      }
      if (b.age > pick.age) pick = b;
    }
    pick.x1 = x1;
    pick.y1 = y1;
    pick.x2 = x2;
    pick.y2 = y2;
    pick.age = 0;
    pick.regen = 0;
    pick.g.visible = true;
    this.build(pick);
  }

  private displace(
    out: Float32Array,
    offset: number,
    count: number,
    x1: number,
    y1: number,
    x2: number,
    y2: number,
    rough: number,
  ): void {
    const last = count - 1;
    out[offset] = x1;
    out[offset + 1] = y1;
    out[offset + last * 2] = x2;
    out[offset + last * 2 + 1] = y2;
    for (let step = last; step > 1; step >>= 1) {
      const half = step >> 1;
      for (let i = half; i < last; i += step) {
        const ax = out[offset + (i - half) * 2];
        const ay = out[offset + (i - half) * 2 + 1];
        const bx = out[offset + (i + half) * 2];
        const by = out[offset + (i + half) * 2 + 1];
        const len = Math.hypot(bx - ax, by - ay);
        const jitter = (this.rng.float() - 0.5) * len * rough;
        // Push the midpoint sideways (perpendicular to the segment).
        const nx = len > 0 ? -(by - ay) / len : 0;
        const ny = len > 0 ? (bx - ax) / len : 0;
        out[offset + i * 2] = (ax + bx) / 2 + nx * jitter;
        out[offset + i * 2 + 1] = (ay + by) / 2 + ny * jitter;
      }
    }
  }

  private build(b: Bolt): void {
    this.displace(b.main, 0, MAIN_POINTS, b.x1, b.y1, b.x2, b.y2, 0.42);
    b.branches = 1 + this.rng.int(MAX_BRANCHES);
    const len = Math.hypot(b.x2 - b.x1, b.y2 - b.y1);
    const dir = Math.atan2(b.y2 - b.y1, b.x2 - b.x1);
    for (let k = 0; k < b.branches; k++) {
      const at = 4 + this.rng.int(MAIN_POINTS - 8);
      const sx = b.main[at * 2];
      const sy = b.main[at * 2 + 1];
      const a = dir + (this.rng.float() - 0.5) * 1.6;
      const l = len * (0.15 + this.rng.float() * 0.25);
      this.displace(
        b.branch,
        k * BRANCH_POINTS * 2,
        BRANCH_POINTS,
        sx,
        sy,
        sx + Math.cos(a) * l,
        sy + Math.sin(a) * l,
        0.5,
      );
    }
  }

  private path(g: Graphics, pts: Float32Array, offset: number, count: number): Graphics {
    g.moveTo(pts[offset], pts[offset + 1]);
    for (let i = 1; i < count; i++) g.lineTo(pts[offset + i * 2], pts[offset + i * 2 + 1]);
    return g;
  }

  update(dt: number): void {
    const c = ELEMENT_COLORS.storm;
    for (const b of this.bolts) {
      if (b.age >= LIFE_S) continue;
      b.age += dt;
      if (b.age >= LIFE_S) {
        b.g.visible = false;
        continue;
      }
      b.regen += dt;
      if (b.regen >= REGEN_S) {
        b.regen = 0;
        this.build(b);
      }
      const fade = 1 - b.age / LIFE_S;
      const g = b.g.clear();
      for (const [width, color, alpha] of [
        [11, c.core, 0.28],
        [4.5, c.core, 0.7],
        [1.8, 0xffffff, 1],
      ] as const) {
        this.path(g, b.main, 0, MAIN_POINTS).stroke({
          width: width * (0.6 + 0.4 * fade),
          color,
          alpha: alpha * fade,
          cap: 'round',
          join: 'round',
        });
        for (let k = 0; k < b.branches; k++) {
          this.path(g, b.branch, k * BRANCH_POINTS * 2, BRANCH_POINTS).stroke({
            width: width * 0.55,
            color,
            alpha: alpha * fade * 0.8,
            cap: 'round',
            join: 'round',
          });
        }
      }
    }
  }
}
