/**
 * Views for every actor that is not a fighter: training dummies, enemies and barrels. A view is
 * rebuilt when its actor slot is reused (generation changes), so enemies of a new wave never
 * inherit an old body.
 */

import { Sprite, type Texture } from 'pixi.js';
import { HEXER } from '../content/enemies';
import { TUNING } from '../content/tuning';
import { ActorKind, type ActorStore } from '../sim/actors';
import { AiState } from '../sim/aiState';
import type { World } from '../sim/world';
import type { EnemyArt } from './bake/enemies';
import { DummyView } from './dummyView';
import { EnemyView } from './enemyView';
import type { InterpolationBuffer } from './interpolation';
import type { Layers } from './renderApp';
import type { SpellPresenter } from './spellPresenter';

interface BarrelView {
  readonly body: Sprite;
  readonly shadow: Sprite;
}

type View =
  | { kind: 'dummy'; view: DummyView }
  | { kind: 'enemy'; view: EnemyView }
  | { kind: 'barrel'; view: BarrelView };

const WINDUP_TICKS: Readonly<Record<number, number>> = {
  1: 0.55 * TUNING.simHz,
  2: 0.6 * TUNING.simHz,
  3: 0.7 * TUNING.simHz,
  4: 0.35 * TUNING.simHz,
  5: 0.5 * TUNING.simHz,
  6: 0.9 * TUNING.simHz,
};

export class ActorViews {
  private readonly views: (View | null)[];
  private readonly generation: Int32Array;
  private readonly pose = {
    x: 0,
    y: 0,
    aim: 0,
    speed: 0,
    windup: 0,
    venting: false,
    timeS: 0,
    dt: 0,
  };

  constructor(
    capacity: number,
    private readonly layers: Layers,
    private readonly dummyTexture: Texture,
    private readonly shadow: Texture,
    private readonly shell: Texture,
    private readonly art: EnemyArt,
  ) {
    this.views = Array.from({ length: capacity }, () => null);
    this.generation = new Int32Array(capacity).fill(-1);
  }

  private drop(i: number): void {
    const v = this.views[i];
    if (!v) return;
    if (v.kind === 'barrel') {
      v.view.body.destroy();
      v.view.shadow.destroy();
    } else {
      v.view.destroy();
    }
    this.views[i] = null;
  }

  private make(a: ActorStore, i: number): View | null {
    switch (a.kind[i]) {
      case ActorKind.Dummy:
        return {
          kind: 'dummy',
          view: new DummyView(this.dummyTexture, this.shadow, this.layers, this.shell),
        };
      case ActorKind.Enemy:
        return {
          kind: 'enemy',
          view: new EnemyView(a.species[i], this.art, this.shadow, this.shell, this.layers),
        };
      case ActorKind.Barrel: {
        const body = new Sprite({ texture: this.art.barrel, anchor: { x: 0.5, y: 0.94 } });
        const shadow = new Sprite({ texture: this.shadow, anchor: 0.5, alpha: 0.5 });
        shadow.scale.set(0.8, 0.6);
        this.layers.actors.addChild(body);
        this.layers.shadows.addChild(shadow);
        return { kind: 'barrel', view: { body, shadow } };
      }
      default:
        return null;
    }
  }

  /** The hit reaction of whatever stands at index i. */
  hit(i: number, angle: number, heavy: boolean): void {
    const v = this.views[i];
    if (!v) return;
    if (v.kind === 'dummy') v.view.hit(angle, heavy);
    else if (v.kind === 'enemy') v.view.hit(heavy);
  }

  /** Height of actor i's middle above its feet (effects aim there). */
  chest(i: number): number {
    const v = this.views[i];
    return v?.kind === 'enemy' ? v.view.chest : 50;
  }

  update(
    world: World,
    interpolation: InterpolationBuffer,
    spells: SpellPresenter,
    alpha: number,
    timeS: number,
    dt: number,
  ): void {
    const a = world.actors;
    const frozen = world.hitStop > 0;
    for (let i = 0; i < this.views.length; i++) {
      const present = i < a.highWater && a.alive[i] === 1 && a.kind[i] !== ActorKind.Fighter;
      if (!present || this.generation[i] !== a.generation[i]) this.drop(i);
      if (!present) continue;
      this.generation[i] = a.generation[i];
      let v = this.views[i];
      if (!v) {
        v = this.make(a, i);
        this.views[i] = v;
        if (!v) continue;
      }
      const x = interpolation.x(a, i, alpha);
      const y = interpolation.y(a, i, alpha);
      switch (v.kind) {
        case 'dummy':
          spells.dressDummy(v.view, a, i, x, y, frozen, timeS, dt);
          v.view.update(x, y, dt);
          break;
        case 'barrel':
          v.view.body.position.set(x, y);
          v.view.body.zIndex = y;
          v.view.shadow.position.set(x, y + 2);
          break;
        case 'enemy': {
          const p = this.pose;
          spells.dressDummy(v.view, a, i, x, y, frozen, timeS, dt);
          p.x = x;
          p.y = y;
          p.aim = (a.aim[i] / 65536) * Math.PI * 2;
          p.speed = Math.sqrt(a.vx[i] * a.vx[i] + a.vy[i] * a.vy[i]);
          const winding =
            a.aiState[i] === AiState.Windup ||
            a.aiState[i] === AiState.Fuse ||
            a.aiState[i] === AiState.Channel;
          const total =
            a.aiState[i] === AiState.Channel
              ? HEXER.telegraphS * TUNING.simHz
              : WINDUP_TICKS[a.species[i]];
          p.windup = winding ? Math.min(1, a.aiTimer[i] / total) : 0;
          p.venting = a.aiState[i] === AiState.Vent;
          p.timeS = timeS;
          p.dt = frozen ? 0 : dt;
          v.view.update(p);
          break;
        }
      }
    }
  }
}
