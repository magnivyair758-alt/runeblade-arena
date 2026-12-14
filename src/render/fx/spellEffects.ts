/**
 * Spell bursts (SPEC §8.1): explosions (flash, fireball, smoke, sparks, ring, scorch, shake),
 * frost and arcane novas, blink, projectile fizzles, element splashes, reaction bursts, shatter.
 */

import { ELEMENT_COLORS } from '../../config/colors';
import { Element } from '../../content/elements';
import { TUNING } from '../../content/tuning';
import { elementColors, type FxKit } from './spellFxKit';

export class SpellFx {
  constructor(private readonly kit: FxKit) {}

  explosion(x: number, y: number, radius: number, element: number, heavy: boolean): void {
    const kit = this.kit;
    const c = elementColors(element);
    const p = kit.fx.particles;
    const k = radius / 70;
    kit.flashes.start(x, y, 0.08, 0xffffff, 2.5 * k, 3.2 * k, 1);
    kit.flashes.start(x, y, 0.42, c.glow, 1.5 * k, 5.2 * k, 0.95);
    kit.flashes.start(x, y, 0.6, c.core, 2 * k, 6.5 * k, 0.7);
    kit.rings.start(x, y, 0.35, c.glow, 0.3 * k, 2.6 * k, 0.9);
    const sparks = kit.reset(p.spark, x, y);
    sparks.speedMin = 350;
    sparks.speedMax = 1100 * Math.sqrt(k);
    sparks.lifeMin = 0.18;
    sparks.lifeMax = 0.45;
    sparks.scaleStart = 0.7;
    sparks.scaleEnd = 0.1;
    sparks.tint = c.glow;
    sparks.drag = 4;
    sparks.stretch = 0.0012;
    kit.glow.emit(sparks, kit.n(heavy ? 46 : 28), kit.random);
    const flame = kit.reset(p.flame, x, y);
    flame.speedMin = 60;
    flame.speedMax = 260 * k;
    flame.lifeMin = 0.3;
    flame.lifeMax = 0.7;
    flame.scaleStart = 1.6 * k;
    flame.scaleEnd = 0.3;
    flame.tint = c.core;
    flame.gravity = -260;
    flame.drag = 2.5;
    kit.glow.emit(flame, kit.n(heavy ? 30 : 18), kit.random);
    const smoke = kit.reset(p.smoke, x, y - 10);
    smoke.speedMin = 30;
    smoke.speedMax = 160 * k;
    smoke.lifeMin = 0.8;
    smoke.lifeMax = 1.5;
    smoke.scaleStart = 1.2 * k;
    smoke.scaleEnd = 2.8 * k;
    smoke.alpha = 0.55;
    smoke.tint = 0x2c2622;
    smoke.gravity = -60;
    smoke.drag = 1.6;
    kit.smoke.emit(smoke, kit.n(heavy ? 14 : 9), kit.random);
    const chips = kit.reset(p.chip, x, y);
    chips.speedMin = 150;
    chips.speedMax = 480;
    chips.lifeMin = 0.4;
    chips.lifeMax = 0.8;
    chips.scaleStart = 0.6;
    chips.scaleEnd = 0.4;
    chips.tint = 0x5b4636;
    chips.gravity = 900;
    chips.spin = 14;
    kit.smoke.emit(chips, kit.n(10), kit.random);
    const s = kit.scorches.start(x, y, 6, 0xffffff, 0.8 * k * 1.2, 0.9 * k * 1.2, 0.85);
    s.sprite.scale.set(s.sprite.scale.x, s.sprite.scale.x * 0.6);
    kit.shake.add(heavy ? TUNING.shakeTrauma.explosion + 0.1 : TUNING.shakeTrauma.explosion);
    kit.shake.punch(heavy ? 0.06 : 0.04);
  }

  nova(x: number, y: number, radius: number, element: number): void {
    const kit = this.kit;
    const c = elementColors(element);
    const p = kit.fx.particles;
    const k = radius / 64;
    kit.flashes.start(x, y - 20, 0.18, c.glow, 1.4, 3, 0.9);
    kit.rings.start(x, y, 0.32, c.glow, 0.2, k, 1);
    kit.rings.start(x, y, 0.45, c.core, 0.15, k * 1.08, 0.7);
    const frost = element === Element.Frost;
    const shards = kit.reset(frost ? p.shard : p.star, x, y - 12);
    shards.speedMin = radius * 2.2;
    shards.speedMax = radius * 3.4;
    shards.lifeMin = 0.25;
    shards.lifeMax = 0.4;
    shards.scaleStart = frost ? 0.9 : 0.7;
    shards.scaleEnd = 0.2;
    shards.tint = c.glow;
    shards.drag = 5;
    shards.stretch = frost ? 0.0006 : 0;
    kit.glow.emit(shards, kit.n(36), kit.random);
    const mist = kit.reset(p.smoke, x, y);
    mist.speedMin = radius * 0.8;
    mist.speedMax = radius * 1.6;
    mist.lifeMin = 0.5;
    mist.lifeMax = 0.9;
    mist.scaleStart = 1;
    mist.scaleEnd = 2.2;
    mist.alpha = 0.35;
    mist.tint = c.glow;
    mist.drag = 3;
    kit.smoke.emit(mist, kit.n(16), kit.random);
    kit.shake.add(TUNING.shakeTrauma.light + 0.08);
  }

  blink(x1: number, y1: number, x2: number, y2: number): void {
    const kit = this.kit;
    const c = ELEMENT_COLORS.storm;
    for (const [x, y, life] of [
      [x1, y1, 0.45],
      [x2, y2, 0.3],
    ] as const) {
      kit.flashes.start(x, y - 24, life, c.core, 1.8, 0.6, 0.9);
      kit.rings.start(x, y, life, c.glow, 0.2, 1.3, 0.85);
      const motes = kit.reset(kit.fx.particles.star, x, y - 24);
      motes.speedMin = 60;
      motes.speedMax = 240;
      motes.lifeMin = 0.2;
      motes.lifeMax = 0.45;
      motes.scaleStart = 0.6;
      motes.tint = c.glow;
      kit.glow.emit(motes, kit.n(14), kit.random);
    }
    // A streak of sparks along the jump.
    const steps = 10;
    for (let s = 0; s <= steps; s++) {
      const t = s / steps;
      const o = kit.reset(kit.fx.particles.dot, x1 + (x2 - x1) * t, y1 + (y2 - y1) * t - 24);
      o.speedMin = 0;
      o.speedMax = 30;
      o.lifeMin = 0.15;
      o.lifeMax = 0.35;
      o.scaleStart = 0.6;
      o.tint = c.core;
      kit.glow.emit(o, 1, kit.random);
    }
  }

  /** A projectile ending without an explosion. */
  fizzle(x: number, y: number, element: number): void {
    const kit = this.kit;
    const c = elementColors(element);
    kit.flashes.start(x, y, 0.14, c.glow, 0.9, 1.6, 0.8);
    const o = kit.reset(
      element === Element.Frost ? kit.fx.particles.shard : kit.fx.particles.star,
      x,
      y,
    );
    o.speedMin = 80;
    o.speedMax = 260;
    o.lifeMin = 0.15;
    o.lifeMax = 0.3;
    o.scaleStart = 0.6;
    o.tint = c.glow;
    o.drag = 4;
    kit.glow.emit(o, kit.n(8), kit.random);
  }

  /** Element splash on a hit (layered on the regular impact sparks). */
  elementHit(x: number, y: number, element: number): void {
    const kit = this.kit;
    if (element === Element.Physical) return;
    const c = elementColors(element);
    const tex =
      element === Element.Tide
        ? kit.fx.particles.drop
        : element === Element.Frost
          ? kit.fx.particles.shard
          : kit.fx.particles.dot;
    const o = kit.reset(tex, x, y);
    o.speedMin = 100;
    o.speedMax = 340;
    o.lifeMin = 0.2;
    o.lifeMax = 0.45;
    o.scaleStart = 0.7;
    o.scaleEnd = 0.15;
    o.tint = c.glow;
    o.gravity = element === Element.Tide ? 800 : 0;
    o.drag = 3;
    kit.glow.emit(o, kit.n(12), kit.random);
    kit.flashes.start(x, y, 0.16, c.core, 1.1, 2, 0.75);
  }

  /** Reaction burst: radial star burst and ring in the reaction's colour. */
  reaction(x: number, y: number, color: number, big: boolean): void {
    const kit = this.kit;
    kit.flashes.start(x, y, 0.3, color, 2, big ? 5 : 3.6, 1);
    kit.rings.start(x, y, 0.45, color, 0.3, big ? 3.4 : 2.6, 1);
    const o = kit.reset(kit.fx.particles.star, x, y);
    o.speedMin = 200;
    o.speedMax = 600;
    o.lifeMin = 0.25;
    o.lifeMax = 0.55;
    o.scaleStart = 1;
    o.scaleEnd = 0.1;
    o.tint = color;
    o.drag = 3.5;
    kit.glow.emit(o, kit.n(big ? 30 : 20), kit.random);
    kit.shake.add(TUNING.shakeTrauma.heavy);
  }

  /** Shatter: 12-20 ice shards flying out (SPEC §8.1 Frost). */
  shatter(x: number, y: number): void {
    const kit = this.kit;
    const o = kit.reset(kit.fx.particles.shard, x, y - 30);
    o.speedMin = 260;
    o.speedMax = 720;
    o.lifeMin = 0.35;
    o.lifeMax = 0.7;
    o.scaleStart = 1.3;
    o.scaleEnd = 0.6;
    o.tint = ELEMENT_COLORS.frost.glow;
    o.gravity = 900;
    o.spin = 16;
    o.drag = 1.2;
    kit.glow.emit(o, kit.n(18), kit.random);
  }
}
