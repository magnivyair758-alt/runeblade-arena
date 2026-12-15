/**
 * Ground zones (SPEC §4.5-4.6, §8.1): oil puddles with a glossy sheen, grass and vines that burn,
 * blacken and grow back, and steam clouds that hide what is inside them.
 */

import { Sprite, type Container } from 'pixi.js';
import type { ZoneStore } from '../sim/zones';
import { ZoneKind, ZoneState } from '../sim/zones';
import type { SpellArt } from './bake/spellArt';
import type { AmbientFx } from './fx/spellAmbient';
import type { Layers } from './renderApp';

const GRASS = 0xffffff;
const ASH = 0x3a3028;
const EMBER = 0xff9a5a;

export class ZoneView {
  private readonly sprites: (Sprite | null)[];
  private readonly layer: Container;
  private readonly art: SpellArt;
  private readonly ambient: AmbientFx;
  /** Smoothed visibility per zone, so props fade in and out. */
  private readonly shown: Float32Array;

  constructor(capacity: number, layers: Layers, art: SpellArt, ambient: AmbientFx) {
    this.sprites = Array.from({ length: capacity }, () => null);
    this.shown = new Float32Array(capacity);
    this.layer = layers.decals;
    this.art = art;
    this.ambient = ambient;
  }

  update(zs: ZoneStore, frozen: boolean, timeS: number, dt: number): void {
    for (let z = 0; z < this.sprites.length; z++) {
      let s = this.sprites[z];
      const alive = z < zs.highWater && zs.alive[z] === 1;
      // Lava, marks, rings and frost belong to HazardView.
      const kind = zs.kind[z];
      if (alive && kind !== ZoneKind.Oil && kind !== ZoneKind.Grass && kind !== ZoneKind.Steam) {
        if (s) s.visible = false;
        continue;
      }
      if (!alive || kind === ZoneKind.Steam) {
        if (s) s.visible = false;
        if (alive && !frozen) this.ambient.steam(zs.x[z], zs.y[z], zs.radius[z], dt);
        continue;
      }
      if (!s) {
        const oil = zs.kind[z] === ZoneKind.Oil;
        s = new Sprite({ texture: oil ? this.art.oil : this.art.grass, anchor: 0.5 });
        s.scale.set((zs.radius[z] * 2.15) / (oil ? 200 : 160));
        s.position.set(zs.x[z], zs.y[z]);
        this.layer.addChild(s);
        this.sprites[z] = s;
        this.shown[z] = 1;
      }
      s.visible = true;
      // Zone slots are reused: an oil slot may come back as grass, somewhere else.
      const oil = kind === ZoneKind.Oil;
      const texture = oil ? this.art.oil : this.art.grass;
      if (s.texture !== texture || s.x !== zs.x[z] || s.y !== zs.y[z]) {
        s.texture = texture;
        s.scale.set((zs.radius[z] * 2.15) / (oil ? 200 : 160));
        s.position.set(zs.x[z], zs.y[z]);
      }
      const state = zs.state[z];
      if (oil) {
        // Used-up oil fades away and seeps back when it regrows.
        const target = state === ZoneState.Ready ? 1 : 0;
        this.shown[z] += (target - this.shown[z]) * Math.min(1, dt * (target ? 1.5 : 6));
        s.alpha = this.shown[z];
        continue;
      }
      if (state === ZoneState.Burning) {
        s.tint = Math.sin(timeS * 20 + z) > 0 ? EMBER : 0xff7a3a;
        if (!frozen) this.ambient.fire(zs.x[z], zs.y[z], zs.radius[z], dt);
      } else {
        s.tint = state === ZoneState.Spent ? ASH : GRASS;
      }
      s.alpha = 1;
    }
  }
}
