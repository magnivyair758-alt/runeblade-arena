/**
 * The glowing placeholder fighter (Phase 0): a hovering rune orb with a floating aim blade, a team
 * ring, contact shadow, light pool and motion afterimages. The full layered character rig replaces
 * the orb in Phase 4; the procedural motion (bob, squash and stretch, trails) carries over.
 */

import { Container, Sprite, type Texture } from 'pixi.js';
import { Pool } from '../core/pool';
import type { SpriteAtlas } from './bake/sprites';
import type { Layers } from './renderApp';

/** Frame data of the attack being performed, in ticks. */
export interface SwingTiming {
  startup: number;
  active: number;
  recovery: number;
  heavy: boolean;
}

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
  /** Swing in progress (null when not attacking), its direction and progress in ticks. */
  swing: SwingTiming | null;
  swingAim: number;
  swingTicks: number;
  comboStep: number;
  dashing: boolean;
  /** Staff kick-back after a bolt, 1 just after firing, easing to 0. */
  recoil: number;
  /** Glow while a spell charges, 0..1. */
  castGlow: number;
}

function outEase(k: number): number {
  return 1 - (1 - k) * (1 - k);
}

/** Ground distance between footsteps, world units. */
const STRIDE = 64;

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
  private staff = false;
  private smoothedSpeed = 0;
  private strideLeft = STRIDE;
  /** True on the frame a foot lands (for footstep sound and dust). */
  stepped = false;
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

  /** Shows the Runeblade, or the Arcane Staff when `staff` is given. */
  setWeapon(staff: Texture | null, blade: Texture): void {
    this.staff = staff !== null;
    this.blade.texture = staff ?? blade;
    this.blade.anchor.set(staff ? 0.12 : 0.04, 0.5);
    this.blade.blendMode = staff ? 'normal' : 'add';
    this.blade.tint = staff ? 0xffffff : 0xfff1d6;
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
    this.body.zIndex = p.y;
    this.squash.rotation = heading;
    this.squash.scale.set(1 + 0.12 * s, 1 - 0.08 * s);
    this.orb.rotation = -heading;

    const pulse = Math.sin(p.timeS * Math.PI * 2 * 0.6);
    this.halo.position.set(ox, oy);
    this.halo.alpha = 0.62 + 0.08 * pulse + 0.12 * s;
    this.halo.scale.set(0.95 + 0.04 * pulse);

    const reach = p.swing && !this.staff ? this.swingBlade(p) : this.idleBlade(p) - p.recoil * 10;
    // Lean into the swing while the blade is out.
    const lean = p.swing && reach > BLADE_DISTANCE ? (reach - BLADE_DISTANCE) * 0.4 : 0;
    this.body.position.set(ox + Math.cos(p.swingAim) * lean, oy + Math.sin(p.swingAim) * lean);
    const hover = p.swing ? 0 : Math.sin(p.timeS * 5.3) * 1.5;
    this.blade.position.set(
      ox + Math.cos(this.bladeAngle) * (reach + hover),
      oy + Math.sin(this.bladeAngle) * (reach + hover) * 0.92,
    );
    this.blade.rotation = this.bladeAngle;
    const out = p.swing ? Math.max(0, (reach - BLADE_DISTANCE) / 16) : 0;
    this.blade.scale.set(1 + out * (p.swing?.heavy ? 0.7 : 0.45), 1 + out * 0.3);
    this.halo.alpha += (p.dashing ? 0.25 : 0) + p.castGlow * 0.5;
    if (this.staff) this.blade.scale.set(1);

    this.stepped = false;
    if (!p.dashing && speed > 40) {
      this.strideLeft -= speed * p.dtS;
      if (this.strideLeft <= 0) {
        this.strideLeft += STRIDE;
        this.stepped = true;
      }
    }
    this.updateTrail(p, speed, ox, oy);
  }

  /** Outside attacks the blade follows the aim quickly, so it reads at once but never jitters. */
  private idleBlade(p: FighterPose): number {
    if (Number.isNaN(this.bladeAngle)) this.bladeAngle = p.aim;
    let delta = p.aim - this.bladeAngle;
    delta = Math.atan2(Math.sin(delta), Math.cos(delta));
    this.bladeAngle += delta * Math.min(1, p.dtS * 28);
    return BLADE_DISTANCE;
  }

  /**
   * Swing animation from frame data: anticipation (pull back to the far side) during startup, a
   * fast sweep through the arc during the active frames, follow-through easing home in recovery.
   * Returns the blade's distance from the orb.
   */
  private swingBlade(p: FighterPose): number {
    const sw = p.swing as SwingTiming;
    const side = p.comboStep % 2 === 0 ? 1 : -1;
    const wind = (sw.heavy ? 1.45 : 1.2) * side;
    const follow = (sw.heavy ? 1.3 : 1.05) * side;
    const t = p.swingTicks;
    if (t < sw.startup) {
      const k = outEase(t / sw.startup);
      this.bladeAngle = p.swingAim - wind * k;
      return BLADE_DISTANCE - 7 * k;
    }
    if (t < sw.startup + sw.active) {
      const k = outEase((t - sw.startup) / sw.active);
      this.bladeAngle = p.swingAim - wind + (wind + follow) * k;
      return BLADE_DISTANCE + (sw.heavy ? 22 : 16);
    }
    const k = Math.min(1, (t - sw.startup - sw.active) / sw.recovery);
    const ease = k * k * (3 - 2 * k);
    this.bladeAngle = p.swingAim + follow * (1 - ease);
    return BLADE_DISTANCE + (sw.heavy ? 22 : 16) * (1 - ease);
  }

  /** Removes every display object of this fighter. */
  /**
   * Knocked out (Battleground): the light goes out of the orb and the blade sheathes; called
   * after update so it overrides the frame's glow.
   */
  setDowned(downed: boolean): void {
    const k = downed ? 0.3 : 1;
    this.body.alpha = k;
    this.ringHolder.alpha = downed ? 0.15 : 1;
    this.blade.visible = !downed;
    if (downed) {
      this.halo.alpha = 0;
      this.lightPool.alpha = 0.05;
    }
  }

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
      this.trailTimer = p.dashing ? TRAIL_INTERVAL_S * 0.4 : TRAIL_INTERVAL_S;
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
      a.sprite.alpha = 0.5 * (1 - t) * (1 - t);
      a.sprite.scale.set(1 - 0.25 * t);
    }
  }
}
