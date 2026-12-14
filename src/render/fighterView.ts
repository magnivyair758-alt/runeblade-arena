/**
 * The glowing placeholder fighter (Phase 0): a hovering rune orb with a floating aim blade, a team
 * ring, contact shadow, light pool and motion afterimages. The full layered character rig replaces
 * the orb in Phase 4; the procedural motion (bob, squash and stretch, trails) carries over.
 */

import { Container, Sprite } from 'pixi.js';
import { Pool } from '../core/pool';
import type { SpriteAtlas } from './bake/sprites';
import type { Layers } from './renderApp';

export interface FighterPose {
  /** Ground position (feet) in world units. */
  x: number;
  y: number;
  vx: number;
  vy: number;
  /** Aim in radians. */
  aim: number;
  /** Seconds since start, and since the last frame. */
  timeS: number;
  dtS: number;
  maxSpeed: number;
}

/** Height of the orb's centre above the ground, in world units. */
const HOVER = 26;
const BLADE_DISTANCE = 30;
const TRAIL_INTERVAL_S = 0.035;
const TRAIL_LIFE_S = 0.22;
const TRAIL_MIN_SPEED = 140;
const WARM = 0xffd9a0;

interface Afterimage {
  sprite: Sprite;
  age: number;
}

export class FighterView {
  private readonly lightPool: Sprite;
  private readonly shadow: Sprite;
  private readonly ringHolder: Container;
  private readonly ring: Sprite;
  private readonly body: Container;
  private readonly squash: Container;
  private readonly orb: Sprite;
  private readonly halo: Sprite;
  private readonly blade: Sprite;
  private readonly trailPool: Pool<Afterimage>;
  private readonly trail: Afterimage[] = [];
  private trailTimer = 0;
  private bladeAngle = Number.NaN;
  private smoothedSpeed = 0;
  /** Orb centre on screen in world units, for aim origin and effects. */
  readonly orbPosition = { x: 0, y: 0 };

  constructor(atlas: SpriteAtlas, layers: Layers, teamColor: number) {
    this.lightPool = new Sprite({ texture: atlas.softDot, anchor: 0.5, tint: WARM, alpha: 0.3 });
    this.lightPool.blendMode = 'add';
    this.lightPool.scale.set(6.4, 3.4);
    this.shadow = new Sprite({ texture: atlas.shadow, anchor: 0.5, alpha: 0.85 });
    this.ringHolder = new Container();
    this.ringHolder.scale.set(1, 0.42);
    this.ring = new Sprite({ texture: atlas.ring, anchor: 0.5, tint: teamColor, alpha: 0.9 });
    this.ring.blendMode = 'add';
    this.ringHolder.addChild(this.ring);

    this.body = new Container();
    this.squash = new Container();
    this.orb = new Sprite({ texture: atlas.orb, anchor: 0.5 });
    this.squash.addChild(this.orb);
    this.body.addChild(this.squash);

    this.halo = new Sprite({ texture: atlas.halo, anchor: 0.5, alpha: 0.6 });
    this.halo.blendMode = 'add';
    this.blade = new Sprite({ texture: atlas.blade, anchor: { x: 0.04, y: 0.5 }, tint: 0xfff1d6 });
    this.blade.blendMode = 'add';

    layers.groundGlow.addChild(this.lightPool, this.ringHolder);
    layers.shadows.addChild(this.shadow);
    layers.actors.addChild(this.body);
    layers.fxAdd.addChild(this.halo, this.blade);

    this.trailPool = new Pool<Afterimage>(
      () => {
        const sprite = new Sprite({ texture: atlas.orb, anchor: 0.5, tint: WARM });
        sprite.blendMode = 'add';
        sprite.visible = false;
        layers.fxAdd.addChildAt(sprite, 0);
        return { sprite, age: 0 };
      },
      (a) => {
        a.sprite.visible = false;
      },
      10,
    );
  }

  update(p: FighterPose): void {
    const speed = Math.hypot(p.vx, p.vy);
    const ratio = Math.min(1, speed / p.maxSpeed);
    this.smoothedSpeed += (ratio - this.smoothedSpeed) * Math.min(1, p.dtS * 14);
    const s = this.smoothedSpeed;

    // Hover bob: slow breathing at rest, quicker while moving.
    const bob = Math.sin(p.timeS * Math.PI * 2 * (0.8 + 2.2 * s)) * (1.4 + 1.2 * s);
    const ox = p.x;
    const oy = p.y - HOVER - bob;
    this.orbPosition.x = ox;
    this.orbPosition.y = oy;

    this.lightPool.position.set(p.x, p.y + 2);
    this.lightPool.alpha = 0.3 + 0.04 * Math.sin(p.timeS * 2.1) + 0.06 * s;
    this.shadow.position.set(p.x, p.y + 3);
    this.shadow.scale.set(1 - 0.08 * (bob / 2.6));
    this.ringHolder.position.set(p.x, p.y + 2);
    this.ring.rotation += p.dtS * (0.5 + 1.5 * s);

    // Squash and stretch along the motion, keeping the orb's lighting fixed.
    const heading = speed > 1 ? Math.atan2(p.vy, p.vx) : this.squash.rotation;
    this.body.position.set(ox, oy);
    this.body.zIndex = p.y;
    this.squash.rotation = heading;
    this.squash.scale.set(1 + 0.12 * s, 1 - 0.08 * s);
    this.orb.rotation = -heading;

    const pulse = Math.sin(p.timeS * Math.PI * 2 * 0.6);
    this.halo.position.set(ox, oy);
    this.halo.alpha = 0.62 + 0.08 * pulse + 0.12 * s;
    this.halo.scale.set(0.95 + 0.04 * pulse);

    // The blade swings quickly toward the aim, so it reads instantly but never jitters.
    if (Number.isNaN(this.bladeAngle)) this.bladeAngle = p.aim;
    let delta = p.aim - this.bladeAngle;
    delta = Math.atan2(Math.sin(delta), Math.cos(delta));
    this.bladeAngle += delta * Math.min(1, p.dtS * 28);
    const hover = Math.sin(p.timeS * 5.3) * 1.5;
    this.blade.position.set(
      ox + Math.cos(this.bladeAngle) * (BLADE_DISTANCE + hover),
      oy + Math.sin(this.bladeAngle) * (BLADE_DISTANCE + hover) * 0.92,
    );
    this.blade.rotation = this.bladeAngle;

    this.updateTrail(p, speed, ox, oy);
  }

  /** Removes every display object of this fighter. */
  destroy(): void {
    for (const a of this.trail) this.trailPool.release(a);
    this.trail.length = 0;
    for (const obj of [
      this.lightPool,
      this.shadow,
      this.ringHolder,
      this.body,
      this.halo,
      this.blade,
    ]) {
      obj.destroy({ children: true });
    }
  }

  private updateTrail(p: FighterPose, speed: number, ox: number, oy: number): void {
    this.trailTimer -= p.dtS;
    if (speed > TRAIL_MIN_SPEED && this.trailTimer <= 0) {
      this.trailTimer = TRAIL_INTERVAL_S;
      const a = this.trailPool.acquire();
      a.age = 0;
      a.sprite.position.set(ox, oy);
      a.sprite.visible = true;
      this.trail.push(a);
    }
    for (let i = this.trail.length - 1; i >= 0; i--) {
      const a = this.trail[i];
      a.age += p.dtS;
      const t = a.age / TRAIL_LIFE_S;
      if (t >= 1) {
        this.trailPool.release(a);
        // Swap-remove: order does not matter and splice would allocate.
        const last = this.trail.pop();
        if (last && last !== a) this.trail[i] = last;
        continue;
      }
      a.sprite.alpha = 0.42 * (1 - t) * (1 - t);
      a.sprite.scale.set(1 - 0.25 * t);
    }
  }
}
