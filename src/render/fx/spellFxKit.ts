/**
 * Shared parts of the spell effects: element colours, a pool of growing and fading sprites, and
 * the kit of particle systems and helpers that SpellFx and AmbientFx both draw with.
 */

import { Sprite, type Container, type Texture } from 'pixi.js';
import { ELEMENT_COLORS } from '../../config/colors';
import type { QualityTier } from '../../config/quality';
import { Element } from '../../content/elements';
import { Rng } from '../../core/rng';
import type { FxAtlas } from '../bake/fx';
import type { Layers } from '../renderApp';
import type { Shake } from '../shake';
import { emitDefaults, ParticleSystem, type EmitOptions } from './particles';

/** Core and glow colour of each element id. */
export function elementColors(element: number): { core: number; glow: number } {
  switch (element) {
    case Element.Fire:
      return ELEMENT_COLORS.fire;
    case Element.Frost:
      return ELEMENT_COLORS.frost;
    case Element.Storm:
      return ELEMENT_COLORS.storm;
    case Element.Tide:
      return ELEMENT_COLORS.tide;
    case Element.Nature:
      return ELEMENT_COLORS.nature;
    case Element.Arcane:
      return ELEMENT_COLORS.arcane;
    default:
      return ELEMENT_COLORS.physical;
  }
}

export interface Timed {
  readonly sprite: Sprite;
  age: number;
  life: number;
  from: number;
  to: number;
  alpha: number;
}

/** Sprites that grow and fade over a short life. */
export class Pool {
  private readonly items: Timed[] = [];
  constructor(layer: Container, texture: Texture, count: number, blend: 'add' | 'normal') {
    for (let n = 0; n < count; n++) {
      const sprite = new Sprite({ texture, anchor: 0.5, visible: false });
      sprite.blendMode = blend;
      layer.addChild(sprite);
      this.items.push({ sprite, age: 1, life: 0, from: 1, to: 1, alpha: 1 });
    }
  }

  start(
    x: number,
    y: number,
    life: number,
    tint: number,
    from: number,
    to: number,
    alpha: number,
  ): Timed {
    let pick = this.items[0];
    for (const it of this.items) {
      if (!it.sprite.visible) {
        pick = it;
        break;
      }
      if (it.age / it.life > pick.age / pick.life) pick = it;
    }
    Object.assign(pick, { age: 0, life, from, to, alpha });
    pick.sprite.position.set(x, y);
    pick.sprite.tint = tint;
    pick.sprite.visible = true;
    pick.sprite.rotation = 0;
    pick.sprite.scale.set(from);
    pick.sprite.alpha = alpha;
    return pick;
  }

  update(dt: number, linearFade: boolean): void {
    for (const it of this.items) {
      if (!it.sprite.visible) continue;
      it.age += dt;
      const t = it.age / it.life;
      if (t >= 1) {
        it.sprite.visible = false;
        continue;
      }
      const ease = 1 - (1 - t) * (1 - t);
      const s = it.from + (it.to - it.from) * ease;
      it.sprite.scale.set(s, s * (it.sprite.scale.y / (it.sprite.scale.x || 1)));
      it.sprite.alpha = it.alpha * (linearFade ? 1 - t : 1 - t * t);
    }
  }
}

export class FxKit {
  readonly glow: ParticleSystem;
  readonly smoke: ParticleSystem;
  readonly flashes: Pool;
  readonly rings: Pool;
  readonly scorches: Pool;
  readonly fx: FxAtlas;
  readonly shake: Shake;
  private readonly rng = new Rng(0x5fe11);
  readonly random = (): number => this.rng.float();
  private readonly o: EmitOptions;
  /** Particle emission scale for the quality tier. */
  private readonly density: number;

  constructor(
    layers: Layers,
    fx: FxAtlas,
    softDot: Texture,
    scorch: Texture,
    tier: QualityTier,
    shake: Shake,
  ) {
    this.fx = fx;
    this.shake = shake;
    const budget = tier.particleBudget;
    this.density = Math.min(1, budget / 4000);
    this.glow = new ParticleSystem(
      layers.fxAdd,
      fx.particles.dot,
      Math.round(budget * 0.32),
      'add',
    );
    this.smoke = new ParticleSystem(
      layers.projectiles,
      fx.particles.dot,
      Math.round(budget * 0.18),
      'normal',
    );
    this.flashes = new Pool(layers.fxAdd, softDot, 14, 'add');
    this.rings = new Pool(layers.fxAdd, fx.ring, 10, 'add');
    this.scorches = new Pool(layers.decals, scorch, 14, 'normal');
    this.o = emitDefaults(fx.particles.dot);
  }

  get particleCount(): number {
    return this.glow.count + this.smoke.count;
  }

  /** The shared emit options, reset to defaults for `texture` at (x, y). */
  reset(texture: Texture, x: number, y: number): EmitOptions {
    Object.assign(this.o, emitDefaults(texture));
    this.o.x = x;
    this.o.y = y;
    return this.o;
  }

  /** A burst size scaled to the quality tier. */
  n(count: number): number {
    return Math.max(1, Math.round(count * this.density));
  }

  /** Emits perSecond * dt * density particles on average (continuous emitters). */
  rate(perSecond: number, dt: number): number {
    const want = perSecond * dt * this.density;
    const whole = Math.floor(want);
    return whole + (this.random() < want - whole ? 1 : 0);
  }

  update(dt: number): void {
    this.glow.update(dt);
    this.smoke.update(dt);
    this.flashes.update(dt, false);
    this.rings.update(dt, false);
    this.scorches.update(dt, true);
  }
}
