/**
 * Continuous spell effects, emitted every frame while something lasts: projectile trails, wave
 * spray, steam clouds, burning grass and status particles on targets (SPEC §8.1).
 */

import { ELEMENT_COLORS } from '../../config/colors';
import { Element } from '../../content/elements';
import { elementColors, type FxKit } from './spellFxKit';

export class AmbientFx {
  constructor(private readonly kit: FxKit) {}

  /** Per-frame trail behind a projectile flying along (vx, vy). */
  trail(x: number, y: number, vx: number, vy: number, element: number, dt: number): void {
    const kit = this.kit;
    const c = elementColors(element);
    const p = kit.fx.particles;
    const back = Math.atan2(-vy, -vx);
    if (element === Element.Fire) {
      const f = kit.reset(p.flame, x, y);
      f.angle = back;
      f.spread = 0.9;
      f.speedMin = 40;
      f.speedMax = 140;
      f.lifeMin = 0.18;
      f.lifeMax = 0.35;
      f.scaleStart = 1.1;
      f.scaleEnd = 0.2;
      f.tint = kit.random() < 0.5 ? c.core : c.glow;
      f.gravity = -120;
      kit.glow.emit(f, kit.rate(90, dt), kit.random);
      const s = kit.reset(p.smoke, x, y);
      s.angle = back;
      s.spread = 0.6;
      s.speedMin = 10;
      s.speedMax = 40;
      s.lifeMin = 0.4;
      s.lifeMax = 0.7;
      s.scaleStart = 0.5;
      s.scaleEnd = 1.2;
      s.alpha = 0.3;
      s.tint = 0x3a302a;
      s.gravity = -40;
      kit.smoke.emit(s, kit.rate(14, dt), kit.random);
      return;
    }
    const o = kit.reset(element === Element.Frost ? p.dot : p.star, x, y);
    o.angle = back;
    o.spread = 0.5;
    o.speedMin = 20;
    o.speedMax = 80;
    o.lifeMin = 0.12;
    o.lifeMax = 0.28;
    o.scaleStart = element === Element.Arcane ? 0.45 : 0.5;
    o.scaleEnd = 0.05;
    o.tint = c.glow;
    kit.glow.emit(o, kit.rate(element === Element.Arcane ? 40 : 55, dt), kit.random);
  }

  /** Spray along a moving wave front: (x, y) its centre, (ux, uy) along the front. */
  waveSpray(
    x: number,
    y: number,
    ux: number,
    uy: number,
    halfWidth: number,
    angle: number,
    dt: number,
  ): void {
    const kit = this.kit;
    const c = ELEMENT_COLORS.tide;
    const count = kit.rate(150, dt);
    for (let k = 0; k < count; k++) {
      const t = kit.random() * 2 - 1;
      const o = kit.reset(
        kit.random() < 0.6 ? kit.fx.particles.drop : kit.fx.particles.dot,
        x + ux * t * halfWidth,
        y + uy * t * halfWidth - 10,
      );
      o.angle = angle - 0.6;
      o.spread = 1.2;
      o.speedMin = 80;
      o.speedMax = 260;
      o.lifeMin = 0.25;
      o.lifeMax = 0.5;
      o.scaleStart = 0.7;
      o.scaleEnd = 0.2;
      o.tint = kit.random() < 0.5 ? c.glow : 0xeaf4ff;
      o.gravity = 700;
      kit.glow.emit(o, 1, kit.random);
    }
  }

  /** Steam cloud body, per frame while the cloud lasts. */
  steam(x: number, y: number, radius: number, dt: number): void {
    const kit = this.kit;
    const o = kit.reset(kit.fx.particles.smoke, x, y);
    o.speedMin = 10;
    o.speedMax = 50;
    o.lifeMin = 0.9;
    o.lifeMax = 1.5;
    o.scaleStart = radius / 30;
    o.scaleEnd = radius / 17;
    o.alpha = 0.5;
    o.tint = 0xc9d6de;
    o.gravity = -30;
    const count = kit.rate(26, dt);
    for (let k = 0; k < count; k++) {
      const a = kit.random() * Math.PI * 2;
      const d = Math.sqrt(kit.random()) * radius * 0.6;
      o.x = x + Math.cos(a) * d;
      o.y = y + Math.sin(a) * d * 0.6 - 20;
      kit.smoke.emit(o, 1, kit.random);
    }
  }

  /** Flames over a burning patch of grass, per frame. */
  fire(x: number, y: number, radius: number, dt: number): void {
    const kit = this.kit;
    const c = ELEMENT_COLORS.fire;
    const o = kit.reset(kit.fx.particles.flame, x, y);
    o.angle = -Math.PI / 2;
    o.spread = 0.5;
    o.speedMin = 40;
    o.speedMax = 120;
    o.lifeMin = 0.3;
    o.lifeMax = 0.6;
    o.scaleStart = 1.4;
    o.scaleEnd = 0.2;
    o.gravity = -200;
    const count = kit.rate(radius * 0.9, dt);
    for (let k = 0; k < count; k++) {
      const a = kit.random() * Math.PI * 2;
      const d = Math.sqrt(kit.random()) * radius * 0.85;
      o.x = x + Math.cos(a) * d;
      o.y = y + Math.sin(a) * d * 0.7;
      o.tint = kit.random() < 0.5 ? c.core : c.glow;
      kit.glow.emit(o, 1, kit.random);
    }
  }

  /** Status particles rising from or dripping off a target at (x, y) (its feet). */
  status(
    x: number,
    y: number,
    burning: boolean,
    chilled: boolean,
    wet: boolean,
    oiled: boolean,
    dt: number,
  ): void {
    const kit = this.kit;
    const p = kit.fx.particles;
    if (burning) {
      const o = kit.reset(p.flame, x, y - 40);
      o.angle = -Math.PI / 2;
      o.spread = 0.8;
      o.speedMin = 30;
      o.speedMax = 90;
      o.lifeMin = 0.25;
      o.lifeMax = 0.5;
      o.scaleStart = 1;
      o.scaleEnd = 0.1;
      o.tint = kit.random() < 0.5 ? ELEMENT_COLORS.fire.core : ELEMENT_COLORS.fire.glow;
      o.gravity = -150;
      const count = kit.rate(30, dt);
      for (let k = 0; k < count; k++) {
        o.x = x + (kit.random() - 0.5) * 34;
        o.y = y - 20 - kit.random() * 70;
        kit.glow.emit(o, 1, kit.random);
      }
    }
    if (chilled) {
      const o = kit.reset(p.smoke, x, y - 20);
      o.speedMin = 5;
      o.speedMax = 25;
      o.lifeMin = 0.6;
      o.lifeMax = 1;
      o.scaleStart = 0.6;
      o.scaleEnd = 1.1;
      o.alpha = 0.35;
      o.tint = ELEMENT_COLORS.frost.glow;
      kit.smoke.emit(o, kit.rate(6, dt), kit.random);
    }
    if (wet || oiled) {
      const o = kit.reset(p.drop, x + (kit.random() - 0.5) * 36, y - 30 - kit.random() * 50);
      o.angle = Math.PI / 2;
      o.spread = 0.2;
      o.speedMin = 10;
      o.speedMax = 40;
      o.lifeMin = 0.3;
      o.lifeMax = 0.5;
      o.scaleStart = 0.55;
      o.scaleEnd = 0.4;
      o.tint = wet ? ELEMENT_COLORS.tide.glow : 0x2a2018;
      o.gravity = 900;
      (wet ? kit.glow : kit.smoke).emit(o, kit.rate(wet ? 5 : 3, dt), kit.random);
    }
  }
}
