/**
 * Threats on the ground (SPEC §6.4 telegraphs, §8.1): every enemy wind-up is drawn in danger red
 * (lunge lanes, bash cones, aim lines, fuse rings, slam circles that fill as the blow nears),
 * marked spots fill toward their burst, meteors fall onto their marks, shockwave rings roll,
 * lava glows, and spawn portals open a second before enemies arrive.
 */

import { Graphics, Sprite, type Texture } from 'pixi.js';
import { DANGER } from '../config/colors';
import { BULWARK, CINDERHULK, HEXER, HUSK, SLINGER, SPARKLING, Species } from '../content/enemies';
import { RUN_TIMING } from '../content/gauntlet';
import { TUNING } from '../content/tuning';
import { ActorKind } from '../sim/actors';
import { AiState } from '../sim/aiState';
import type { World } from '../sim/world';
import { MarkKind, ZoneKind } from '../sim/zones';
import type { EnemyArt } from './bake/enemies';
import type { Layers } from './renderApp';

const RED = DANGER.core;
const EMBER = 0xff8a3a;
const T = (s: number): number => s * TUNING.simHz;
const WINDUP: Readonly<Record<number, number>> = {
  [Species.Husk]: T(HUSK.telegraphS),
  [Species.Bulwark]: T(BULWARK.telegraphS),
  [Species.Slinger]: T(SLINGER.telegraphS),
  [Species.Hexer]: T(0.35),
  [Species.Sparkling]: T(SPARKLING.fuseS),
  [Species.Cinderhulk]: T(CINDERHULK.slam.telegraphS),
};
const MARK_TICKS: Readonly<Record<number, number>> = {
  [MarkKind.Hex]: T(HEXER.telegraphS),
  [MarkKind.Meteor]: T(CINDERHULK.meteors.telegraphS),
  [MarkKind.LavaPool]: T(CINDERHULK.lava.telegraphS),
};
const PORTAL_S = RUN_TIMING.spawnTelegraphS;

interface Portal {
  x: number;
  y: number;
  age: number;
}

export class HazardView {
  private readonly ground = new Graphics();
  private readonly lava: (Sprite | null)[];
  private readonly glow: (Sprite | null)[];
  private readonly meteors: (Sprite | null)[];
  private readonly portals: Portal[] = [];
  private readonly layers: Layers;
  private readonly art: EnemyArt;

  constructor(capacity: number, layers: Layers, art: EnemyArt) {
    this.layers = layers;
    this.art = art;
    this.ground.blendMode = 'add';
    layers.groundGlow.addChild(this.ground);
    this.lava = Array.from({ length: capacity }, () => null);
    this.glow = Array.from({ length: capacity }, () => null);
    this.meteors = Array.from({ length: capacity }, () => null);
  }

  /** A spawn mark appeared (SimEventType.SpawnMark). */
  portal(x: number, y: number): void {
    const p =
      this.portals.find((q) => q.age >= PORTAL_S) ??
      (this.portals.length < 40 ? { x, y, age: 0 } : null);
    if (!p) return;
    p.x = x;
    p.y = y;
    p.age = 0;
    if (!this.portals.includes(p)) this.portals.push(p);
  }

  private sprite(
    list: (Sprite | null)[],
    z: number,
    texture: Texture,
    layer: 'decals' | 'fxAdd' | 'projectiles',
  ): Sprite {
    let s = list[z];
    if (!s) {
      s = new Sprite({ texture, anchor: 0.5 });
      if (layer === 'fxAdd') s.blendMode = 'add';
      this.layers[layer].addChild(s);
      list[z] = s;
    }
    s.visible = true;
    return s;
  }

  private hide(z: number): void {
    for (const list of [this.lava, this.glow, this.meteors]) {
      const s = list[z];
      if (s) s.visible = false;
    }
  }

  update(world: World, alpha: number, timeS: number, dt: number): void {
    const g = this.ground.clear();
    const a = world.actors;
    const frozen = world.hitStop > 0;
    const flicker = 0.75 + 0.25 * Math.sin(timeS * 26);
    for (let i = 0; i < a.highWater; i++) {
      if (a.alive[i] !== 1 || a.kind[i] !== ActorKind.Enemy) continue;
      const state = a.aiState[i];
      if (state !== AiState.Windup && state !== AiState.Fuse) continue;
      const species = a.species[i];
      const t = Math.min(1, (a.aiTimer[i] + (frozen ? 0 : alpha)) / WINDUP[species]);
      const x = a.x[i];
      const y = a.y[i];
      const angle = (a.aim[i] / 65536) * Math.PI * 2;
      switch (species) {
        case Species.Husk: {
          // A lane from the body to where the lunge ends.
          const nx = -Math.sin(angle) * a.radius[i];
          const ny = Math.cos(angle) * a.radius[i];
          const ex = a.aiX[i];
          const ey = a.aiY[i];
          g.poly([x + nx, y + ny, ex + nx, ey + ny, ex - nx, ey - ny, x - nx, y - ny])
            .fill({ color: RED, alpha: 0.12 + 0.28 * t })
            .stroke({ width: 2, color: RED, alpha: 0.7 * flicker });
          break;
        }
        case Species.Bulwark: {
          const r = a.radius[i] + BULWARK.reach + 20;
          g.moveTo(x, y)
            .arc(x, y, r, angle - 1.05, angle + 1.05)
            .lineTo(x, y)
            .fill({ color: RED, alpha: 0.12 + 0.3 * t })
            .stroke({ width: 2, color: RED, alpha: 0.7 * flicker });
          break;
        }
        case Species.Slinger: {
          const ex = x + Math.cos(angle) * 900;
          const ey = y + Math.sin(angle) * 900;
          g.moveTo(x, y - 30)
            .lineTo(ex, ey - 30)
            .stroke({
              width: 1.5 + 3 * t,
              color: RED,
              alpha: (0.25 + 0.6 * t) * flicker,
              cap: 'round',
            });
          break;
        }
        case Species.Sparkling:
          g.circle(x, y, SPARKLING.blastRadius)
            .fill({ color: RED, alpha: 0.1 + 0.3 * t })
            .stroke({ width: 2, color: RED, alpha: flicker });
          break;
        case Species.Cinderhulk:
          g.circle(a.aiX[i], a.aiY[i], CINDERHULK.slam.radius).stroke({
            width: 3,
            color: RED,
            alpha: 0.9 * flicker,
          });
          g.circle(a.aiX[i], a.aiY[i], CINDERHULK.slam.radius * t).fill({
            color: RED,
            alpha: 0.32,
          });
          break;
        default:
          break;
      }
    }

    const zs = world.zones;
    for (let z = 0; z < this.lava.length; z++) {
      if (z >= zs.highWater || zs.alive[z] !== 1) {
        this.hide(z);
        continue;
      }
      const kind = zs.kind[z];
      const x = zs.x[z];
      const y = zs.y[z];
      const r = zs.radius[z];
      if (kind === ZoneKind.Lava) {
        const falling = this.meteors[z];
        if (falling) falling.visible = false;
        const s = this.sprite(this.lava, z, this.art.lava, 'decals');
        s.position.set(x, y);
        s.scale.set((r * 2.3) / 96, (r * 2.3 * 0.8) / 96);
        // Pools appear and fade; cracks just glow.
        s.alpha = zs.life[z] > 0 ? Math.min(1, zs.timer[z] / 20, zs.life[z] / 40) : 1;
        const glow = this.sprite(this.glow, z, this.art.lava, 'fxAdd');
        glow.position.set(x, y);
        glow.scale.set((r * 2.8) / 96, (r * 2.4) / 96);
        glow.alpha = s.alpha * (0.35 + 0.12 * Math.sin(timeS * 2.4 + z));
        continue;
      }
      this.hide(z);
      if (kind === ZoneKind.Mark) {
        const total = MARK_TICKS[zs.variant[z]];
        const t = 1 - zs.life[z] / total;
        const color = zs.variant[z] === MarkKind.LavaPool ? EMBER : RED;
        g.circle(x, y, r).stroke({ width: 3, color, alpha: 0.85 * flicker });
        g.circle(x, y, r * t).fill({ color, alpha: 0.28 });
        if (zs.variant[z] === MarkKind.Meteor) {
          // The meteor drops onto its mark.
          const m = this.sprite(this.meteors, z, this.art.meteor, 'projectiles');
          m.position.set(x + (1 - t) * 160, y - (1 - t) * 700);
          m.scale.set(0.8 + t * 0.7);
          m.rotation = timeS * 4;
          m.zIndex = y;
        }
      } else if (kind === ZoneKind.Ring) {
        g.circle(x, y, r).stroke({ width: CINDERHULK.slam.ringWidth, color: EMBER, alpha: 0.55 });
        g.circle(x, y, r).stroke({ width: 4, color: 0xffe0a0, alpha: 0.9 });
      } else if (kind === ZoneKind.Frost) {
        g.circle(x, y, r).fill({ color: 0x8fe8ff, alpha: 0.12 * Math.min(1, zs.life[z] / 30) });
      }
    }

    for (const p of this.portals) {
      if (p.age >= PORTAL_S) continue;
      p.age += dt;
      const t = Math.min(1, p.age / PORTAL_S);
      const r = 18 + 30 * t;
      g.circle(p.x, p.y, r).stroke({ width: 3, color: EMBER, alpha: 0.8 });
      g.circle(p.x, p.y, r * 0.6).fill({ color: RED, alpha: 0.25 + 0.25 * t });
    }
  }
}
