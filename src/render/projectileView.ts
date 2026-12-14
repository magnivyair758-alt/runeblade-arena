/**
 * Projectile sprites (SPEC §8.1 "Projectile trails"): a bright core and a soft halo per projectile,
 * placed between ticks along their velocity, with per-frame trails; waves draw a foaming crest.
 */

import { Container, Sprite, type Texture } from 'pixi.js';
import { Element } from '../content/elements';
import { TICK_S } from '../content/tuning';
import { ProjectileFlag, type ProjectileStore } from '../sim/projectiles';
import type { SpellArt } from './bake/spellArt';
import type { AmbientFx } from './fx/spellAmbient';
import { elementColors } from './fx/spellFxKit';
import type { Layers } from './renderApp';

interface View {
  readonly root: Container;
  readonly core: Sprite;
  readonly halo: Sprite;
  generation: number;
}

export class ProjectileView {
  private readonly views: (View | null)[];
  private readonly layer: Container;
  private readonly art: SpellArt;
  private readonly softDot: Texture;
  private readonly ambient: AmbientFx;

  constructor(
    capacity: number,
    layers: Layers,
    art: SpellArt,
    softDot: Texture,
    ambient: AmbientFx,
  ) {
    this.views = Array.from({ length: capacity }, () => null);
    this.layer = layers.fxAdd;
    this.art = art;
    this.softDot = softDot;
    this.ambient = ambient;
  }

  private make(): View {
    const root = new Container();
    const halo = new Sprite({ texture: this.softDot, anchor: 0.5 });
    const core = new Sprite({ texture: this.art.fireCore, anchor: 0.5 });
    halo.blendMode = 'add';
    core.blendMode = 'add';
    root.addChild(halo, core);
    this.layer.addChild(root);
    return { root, core, halo, generation: -1 };
  }

  private style(v: View, ps: ProjectileStore, p: number): void {
    const element = ps.element[p];
    const c = elementColors(element);
    const wave = (ps.flags[p] & ProjectileFlag.Wave) !== 0;
    v.halo.tint = c.core;
    v.core.tint = 0xffffff;
    v.core.anchor.set(0.5);
    if (wave) {
      v.core.texture = this.art.waveCrest;
      v.core.anchor.set(0.8, 0.5);
      v.core.scale.set(1.2, (ps.halfWidth[p] * 2.15) / 256);
      v.core.blendMode = 'normal';
      v.halo.scale.set(1.6, (ps.halfWidth[p] * 2) / 32);
      v.halo.alpha = 0.35;
      return;
    }
    v.core.blendMode = 'add';
    v.halo.alpha = 0.7;
    if (element === Element.Fire) {
      v.core.texture = this.art.fireCore;
      v.core.scale.set(0.75);
      v.halo.scale.set(3.4);
    } else if (element === Element.Frost) {
      v.core.texture = this.art.iceShard;
      v.core.scale.set(1);
      v.halo.scale.set(1.4);
      v.halo.alpha = 0.5;
    } else {
      v.core.texture = this.art.arcaneBolt;
      v.core.scale.set(0.9);
      v.halo.scale.set(1.6);
    }
  }

  /** Places every projectile for this frame; `frozen` holds them still during hit-stop. */
  update(ps: ProjectileStore, alpha: number, frozen: boolean, timeS: number, dt: number): void {
    const back = frozen ? 0 : (1 - alpha) * TICK_S;
    for (let p = 0; p < this.views.length; p++) {
      let v = this.views[p];
      if (p >= ps.highWater || ps.alive[p] !== 1) {
        if (v) v.root.visible = false;
        continue;
      }
      if (!v) {
        v = this.make();
        this.views[p] = v;
      }
      if (v.generation !== ps.generation[p]) {
        v.generation = ps.generation[p];
        this.style(v, ps, p);
      }
      v.root.visible = true;
      // The sim position is the end of this tick; step back along the velocity to now.
      const x = ps.x[p] - ps.vx[p] * back;
      const y = ps.y[p] - ps.vy[p] * back;
      const lift = (ps.flags[p] & ProjectileFlag.Wave) !== 0 ? 0 : 26;
      v.root.position.set(x, y - lift);
      v.root.zIndex = y;
      const angle = Math.atan2(ps.vy[p], ps.vx[p]);
      v.root.rotation = angle;
      const element = ps.element[p];
      if (element === Element.Fire) v.core.rotation = timeS * 9;
      if ((ps.flags[p] & ProjectileFlag.Wave) !== 0) {
        const ux = -Math.sin(angle);
        const uy = Math.cos(angle);
        if (!frozen) this.ambient.waveSpray(x, y, ux, uy, ps.halfWidth[p], angle, dt);
      } else if (!frozen) {
        this.ambient.trail(x, y - lift, ps.vx[p], ps.vy[p], element, dt);
      }
    }
  }
}
