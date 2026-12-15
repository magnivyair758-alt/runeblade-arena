/**
 * Ambient motes: slow glowing dust drifting up through the arena light (SPEC §6.2 mood).
 * Render-only, from its own seeded generator so screenshots are reproducible.
 */

import { Sprite, type Container, type Texture } from 'pixi.js';
import { Rng } from '../core/rng';

interface Mote {
  readonly sprite: Sprite;
  x: number;
  y: number;
  readonly speed: number;
  readonly sway: number;
  readonly swayRate: number;
  readonly phase: number;
  readonly baseAlpha: number;
}

export class AmbientMotes {
  private readonly motes: Mote[] = [];
  private readonly top: number;
  private readonly bottom: number;

  constructor(
    layer: Container,
    texture: Texture,
    tint: number,
    area: { x: number; y: number; width: number; height: number },
    count: number,
    seed: number,
  ) {
    const rng = new Rng(seed);
    this.top = area.y - 40;
    this.bottom = area.y + area.height + 40;
    for (let i = 0; i < count; i++) {
      const sprite = new Sprite({ texture, anchor: 0.5, tint });
      sprite.blendMode = 'add';
      sprite.scale.set(rng.range(0.06, 0.16));
      layer.addChild(sprite);
      this.motes.push({
        sprite,
        x: area.x + rng.float() * area.width,
        y: area.y + rng.float() * area.height,
        speed: rng.range(6, 18),
        sway: rng.range(8, 28),
        swayRate: rng.range(0.2, 0.6),
        phase: rng.range(0, Math.PI * 2),
        baseAlpha: rng.range(0.35, 0.85),
      });
    }
  }

  /** Changes the motes' colour (a new arena palette). */
  recolor(tint: number): void {
    for (const m of this.motes) m.sprite.tint = tint;
  }

  update(timeS: number, dtS: number): void {
    const span = this.bottom - this.top;
    for (const m of this.motes) {
      m.y -= m.speed * dtS;
      if (m.y < this.top) m.y += span;
      const swing = Math.sin(timeS * m.swayRate * Math.PI * 2 + m.phase);
      m.sprite.position.set(m.x + swing * m.sway, m.y);
      m.sprite.alpha = m.baseAlpha * (0.6 + 0.4 * Math.sin(timeS * 1.7 + m.phase * 3));
    }
  }
}
