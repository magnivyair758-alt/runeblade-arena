/**
 * Effects director (SPEC §8.1): turns simulation events into layered feedback that starts in the
 * same frame: sword smear, velocity-stretched sparks, glint, light pulse, debris, shockwave ring,
 * dash dust, screen shake and zoom punch. Pools everything; random numbers come from a seeded
 * generator so screenshots are reproducible.
 */

import { Sprite, type Container, type Texture } from 'pixi.js';
import type { QualityTier } from '../../config/quality';
import { TUNING } from '../../content/tuning';
import { Rng } from '../../core/rng';
import type { FxAtlas } from '../bake/fx';
import type { Layers } from '../renderApp';
import type { Shake } from '../shake';
import { emitDefaults, ParticleSystem, type EmitOptions } from './particles';

const WARM_WHITE = 0xffe9c2;
const GOLD = 0xffcf6e;
const STRAW = 0xc9a66b;
const DUST = 0x8c8070;

interface TimedSprite {
  readonly sprite: Sprite;
  age: number;
  life: number;
  scaleFrom: number;
  scaleTo: number;
  alpha: number;
  spinFrom: number;
  spinTo: number;
  baseRotation: number;
  flip: number;
}

/** A small pool of additive sprites animated by age (smears, rings, light pulses). */
class SpritePool {
  private readonly items: TimedSprite[] = [];

  constructor(layer: Container, texture: Texture, count: number) {
    for (let n = 0; n < count; n++) {
      const sprite = new Sprite({ texture, anchor: 0.5, visible: false });
      sprite.blendMode = 'add';
      layer.addChild(sprite);
      this.items.push({
        sprite,
        age: 1,
        life: 0,
        scaleFrom: 1,
        scaleTo: 1,
        alpha: 1,
        spinFrom: 0,
        spinTo: 0,
        baseRotation: 0,
        flip: 1,
      });
    }
  }

  /** Starts the oldest free (or oldest) sprite and returns it for setup. */
  start(x: number, y: number, life: number, tint: number): TimedSprite {
    let pick = this.items[0];
    for (const item of this.items) {
      if (item.age >= item.life) {
        pick = item;
        break;
      }
      if (item.age > pick.age) pick = item;
    }
    pick.age = 0;
    pick.life = life;
    pick.sprite.position.set(x, y);
    pick.sprite.tint = tint;
    pick.sprite.visible = true;
    pick.spinFrom = 0;
    pick.spinTo = 0;
    pick.baseRotation = 0;
    pick.flip = 1;
    return pick;
  }

  update(dt: number): void {
    for (const item of this.items) {
      if (!item.sprite.visible) continue;
      item.age += dt;
      const t = item.age / item.life;
      if (t >= 1) {
        item.sprite.visible = false;
        continue;
      }
      const ease = 1 - (1 - t) * (1 - t);
      const s = item.scaleFrom + (item.scaleTo - item.scaleFrom) * ease;
      item.sprite.scale.set(s, s * item.flip);
      item.sprite.rotation =
        item.baseRotation + item.spinFrom + (item.spinTo - item.spinFrom) * Math.min(1, t * 1.6);
      item.sprite.alpha = item.alpha * (1 - t * t);
    }
  }
}

export class FxDirector {
  private readonly sparks: ParticleSystem;
  private readonly dust: ParticleSystem;
  private readonly smears: SpritePool;
  private readonly rings: SpritePool;
  private readonly pulses: SpritePool;
  private readonly fx: FxAtlas;
  private readonly shake: Shake;
  private readonly rng = new Rng(0xf00d);
  private readonly random = (): number => this.rng.float();
  private readonly o: EmitOptions;

  constructor(layers: Layers, fx: FxAtlas, softDot: Texture, tier: QualityTier, shake: Shake) {
    this.fx = fx;
    this.shake = shake;
    const budget = tier.particleBudget;
    this.pulses = new SpritePool(layers.fxAdd, softDot, 8);
    this.smears = new SpritePool(layers.fxAdd, fx.slash, 6);
    this.rings = new SpritePool(layers.fxAdd, fx.ring, 4);
    this.dust = new ParticleSystem(
      layers.decals,
      fx.particles.dot,
      Math.round(budget * 0.15),
      'normal',
    );
    this.sparks = new ParticleSystem(
      layers.fxAdd,
      fx.particles.dot,
      Math.round(budget * 0.35),
      'add',
    );
    this.o = emitDefaults(fx.particles.dot);
  }

  /** Live particles, for the debug overlay. */
  get particleCount(): number {
    return this.sparks.count + this.dust.count;
  }

  private reset(texture: Texture, x: number, y: number): EmitOptions {
    Object.assign(this.o, emitDefaults(texture));
    this.o.x = x;
    this.o.y = y;
    return this.o;
  }

  /** Sword smear for a swing that comes out at (x, y) toward `angle` (radians). */
  swing(x: number, y: number, angle: number, step: number, heavy: boolean): void {
    const side = step % 2 === 0 ? 1 : -1;
    const s = this.smears.start(x, y, heavy ? 0.2 : 0.14, heavy ? GOLD : WARM_WHITE);
    s.baseRotation = angle;
    s.flip = side;
    s.spinFrom = -0.55 * side;
    s.spinTo = 0.1 * side;
    s.scaleFrom = heavy ? 1.05 : 0.9;
    s.scaleTo = heavy ? 1.25 : 1.02;
    s.alpha = heavy ? 1 : 0.85;
  }

  /** Impact at (x, y); `angle` is the hit direction in radians. */
  impact(x: number, y: number, angle: number, heavy: boolean, kill: boolean): void {
    const p = this.fx.particles;
    const o = this.reset(p.spark, x, y);
    o.angle = angle;
    o.spread = heavy ? 2.2 : 1.5;
    o.speedMin = heavy ? 450 : 380;
    o.speedMax = heavy ? 1300 : 980;
    o.lifeMin = 0.12;
    o.lifeMax = heavy ? 0.34 : 0.26;
    o.scaleStart = heavy ? 0.7 : 0.55;
    o.scaleEnd = 0.1;
    o.tint = heavy ? GOLD : WARM_WHITE;
    o.drag = 6;
    o.stretch = 0.0011;
    this.sparks.emit(o, heavy ? 26 : 12, this.random);

    const glint = this.reset(p.star, x, y);
    glint.speedMin = glint.speedMax = 0;
    glint.lifeMin = glint.lifeMax = heavy ? 0.16 : 0.12;
    glint.scaleStart = heavy ? 2.6 : 1.7;
    glint.scaleEnd = 0.4;
    this.sparks.emit(glint, 1, this.random);

    const chips = this.reset(p.chip, x, y);
    chips.angle = angle;
    chips.spread = 2.4;
    chips.speedMin = 120;
    chips.speedMax = heavy ? 420 : 300;
    chips.lifeMin = 0.4;
    chips.lifeMax = 0.75;
    chips.scaleStart = 0.55;
    chips.scaleEnd = 0.4;
    chips.tint = STRAW;
    chips.gravity = 900;
    chips.spin = 12;
    chips.drag = 1.5;
    this.dust.emit(chips, heavy ? 9 : 4, this.random);

    const pulse = this.pulses.start(x, y, heavy ? 0.2 : 0.14, heavy ? GOLD : WARM_WHITE);
    pulse.scaleFrom = heavy ? 2.2 : 1.4;
    pulse.scaleTo = heavy ? 3.4 : 2.2;
    pulse.alpha = heavy ? 0.85 : 0.6;

    if (heavy) {
      const ring = this.rings.start(x, y, 0.26, WARM_WHITE);
      ring.scaleFrom = 0.25;
      ring.scaleTo = 2.4;
      ring.alpha = 0.9;
      this.shake.punch(0.04);
    }
    this.shake.add(
      kill
        ? TUNING.shakeTrauma.explosion
        : heavy
          ? TUNING.shakeTrauma.heavy
          : TUNING.shakeTrauma.light,
    );
    if (kill) this.burst(x, y);
  }

  /** A target breaking: gold motes rising from it, a wide ring. */
  burst(x: number, y: number): void {
    const o = this.reset(this.fx.particles.dot, x, y - 20);
    o.angle = -Math.PI / 2;
    o.spread = Math.PI * 1.2;
    o.speedMin = 80;
    o.speedMax = 300;
    o.lifeMin = 0.6;
    o.lifeMax = 1.1;
    o.scaleStart = 0.55;
    o.scaleEnd = 0.1;
    o.tint = GOLD;
    o.gravity = -140;
    o.drag = 1.8;
    this.sparks.emit(o, 34, this.random);
    const ring = this.rings.start(x, y, 0.4, GOLD);
    ring.scaleFrom = 0.4;
    ring.scaleTo = 3.6;
    ring.alpha = 1;
  }

  /** Dust kicked up where a dash starts. */
  dash(x: number, y: number, angle: number): void {
    const o = this.reset(this.fx.particles.smoke, x, y);
    o.angle = angle + Math.PI;
    o.spread = 1.6;
    o.speedMin = 40;
    o.speedMax = 140;
    o.lifeMin = 0.35;
    o.lifeMax = 0.6;
    o.scaleStart = 0.7;
    o.scaleEnd = 1.6;
    o.alpha = 0.45;
    o.tint = DUST;
    o.drag = 3;
    this.dust.emit(o, 6, this.random);
    const motes = this.reset(this.fx.particles.dot, x, y - 20);
    motes.angle = angle + Math.PI;
    motes.spread = 1.2;
    motes.speedMin = 60;
    motes.speedMax = 220;
    motes.lifeMin = 0.2;
    motes.lifeMax = 0.4;
    motes.scaleStart = 0.4;
    motes.tint = WARM_WHITE;
    this.sparks.emit(motes, 8, this.random);
  }

  /** A small puff where a foot lands. */
  footstep(x: number, y: number): void {
    const o = this.reset(this.fx.particles.smoke, x, y);
    o.speedMin = 8;
    o.speedMax = 30;
    o.lifeMin = 0.3;
    o.lifeMax = 0.45;
    o.scaleStart = 0.35;
    o.scaleEnd = 0.7;
    o.alpha = 0.25;
    o.tint = DUST;
    this.dust.emit(o, 1, this.random);
  }

  update(dt: number): void {
    this.sparks.update(dt);
    this.dust.update(dt);
    this.smears.update(dt);
    this.rings.update(dt);
    this.pulses.update(dt);
  }
}
