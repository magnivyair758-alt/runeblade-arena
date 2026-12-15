/**
 * A fighter (SPEC §7.3): a hooded rune knight built from baked parts (legs, torso, arms, hood,
 * glowing eyes, a verlet cape in the team colour) with procedural motion: walk cycle and bob,
 * lean into velocity, idle breathing, squash on dash, anticipation and follow-through on swings
 * from frame data, a raised guard, a wobble when staggered, a white flash when hit. The glowing
 * rune blade floats from the hand; a team ring, shadow, light pool and afterimages stay.
 */

import { Container, Sprite, type Texture } from 'pixi.js';
import { Pool } from '../core/pool';
import type { RigArt } from './bake/rig';
import type { SpriteAtlas } from './bake/sprites';
import { Cape } from './cape';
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
  /** Holding the guard. */
  guarding: boolean;
  /** Staggered, flinching or stunned. */
  staggered: boolean;
  /** Knockback speed, world units per second: a launched fighter flies and tumbles. */
  knock: number;
}

function outEase(k: number): number {
  return 1 - (1 - k) * (1 - k);
}

/** Ground distance between footsteps, world units. */
const STRIDE = 64;
/** Drawing scale of the rig: parts are drawn at 1, shown a fifth larger to read on phones. */
const RIG = 1.2;
/** Chest height above the feet: aim origin and effects. */
const CHEST = 34 * RIG;
const SHOULDER_Y = -38;
const SHOULDER_X = 7;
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
  /** Feet at the origin; flipped with scale.x to face left. */
  private readonly body = new Container();
  private readonly lean = new Container();
  private readonly legBack: Sprite;
  private readonly legFront: Sprite;
  private readonly torso: Sprite;
  private readonly armBack: Sprite;
  private readonly armFront: Sprite;
  private readonly head = new Container();
  private readonly hood: Sprite;
  private readonly eyes: Sprite;
  private readonly cape: Cape;
  private readonly guard: Sprite;
  private readonly halo: Sprite;
  private readonly blade: Sprite;
  private readonly flashGhost: Sprite;
  private readonly art: RigArt;
  private readonly trailPool: Pool<Afterimage>;
  private readonly trail: Afterimage[] = [];
  private trailTimer = 0;
  private bladeAngle = Number.NaN;
  private staff = false;
  private smoothedSpeed = 0;
  private strideLeft = STRIDE;
  private walkPhase = 0;
  private face = 1;
  private flash = 0;
  private downed = false;
  /** True on the frame a foot lands (for footstep sound and dust). */
  stepped = false;
  /** Chest position in world units, for aim origin and effects. */
  readonly orbPosition = { x: 0, y: 0 };

  constructor(atlas: SpriteAtlas, rig: RigArt, layers: Layers, teamColor: number) {
    this.art = rig;
    this.lightPool = new Sprite({ texture: atlas.softDot, anchor: 0.5, tint: WARM, alpha: 0.3 });
    this.lightPool.blendMode = 'add';
    this.lightPool.scale.set(6.4, 3.4);
    this.shadow = new Sprite({ texture: atlas.shadow, anchor: 0.5, alpha: 0.85 });
    this.ringHolder = new Container();
    this.ringHolder.scale.set(1, 0.42);
    this.ring = new Sprite({ texture: atlas.ring, anchor: 0.5, tint: teamColor, alpha: 0.9 });
    this.ring.blendMode = 'add';
    this.ringHolder.addChild(this.ring);

    this.legBack = new Sprite({ texture: rig.leg, anchor: { x: 0.5, y: 0.04 }, tint: 0xb8b8c8 });
    this.legFront = new Sprite({ texture: rig.leg, anchor: { x: 0.5, y: 0.04 } });
    this.torso = new Sprite({ texture: rig.torso, anchor: { x: 0.5, y: 1 } });
    this.armBack = new Sprite({ texture: rig.arm, anchor: { x: 0.5, y: 0.1 }, tint: 0xa8a8b8 });
    this.armFront = new Sprite({ texture: rig.arm, anchor: { x: 0.5, y: 0.1 } });
    this.hood = new Sprite({ texture: rig.hood, anchor: 0.5 });
    this.eyes = new Sprite({ texture: rig.eyes, anchor: 0.5, tint: 0xffe2a8 });
    this.eyes.blendMode = 'add';
    this.head.addChild(this.hood, this.eyes);
    this.legBack.position.set(-4, -21);
    this.legFront.position.set(4, -21);
    this.torso.position.set(0, -18);
    this.head.position.set(0, -50);
    this.lean.addChild(this.legBack, this.armBack, this.legFront, this.torso, this.head);
    this.lean.addChild(this.armFront);
    this.body.addChild(this.lean);

    this.cape = new Cape(rig.cape, teamColor, layers.actors);
    this.guard = new Sprite({ texture: rig.guardArc, anchor: { x: 0.2, y: 0.5 }, tint: 0xbfe8ff });
    this.guard.blendMode = 'add';
    this.guard.scale.set(1, 1.2);
    this.halo = new Sprite({ texture: atlas.halo, anchor: 0.5, alpha: 0.35, tint: teamColor });
    this.halo.blendMode = 'add';
    this.halo.scale.set(0.7);
    this.blade = new Sprite({ texture: atlas.blade, anchor: { x: 0.04, y: 0.5 }, tint: 0xfff1d6 });
    this.blade.blendMode = 'add';
    this.flashGhost = new Sprite({
      texture: rig.ghost,
      anchor: { x: 0.5, y: 0.9 },
      visible: false,
    });
    this.flashGhost.blendMode = 'add';
    this.flashGhost.scale.set(RIG);

    layers.groundGlow.addChild(this.lightPool, this.ringHolder, this.halo);
    layers.shadows.addChild(this.shadow);
    layers.actors.addChild(this.body);
    layers.fxAdd.addChild(this.guard, this.blade, this.flashGhost);

    this.trailPool = new Pool<Afterimage>(
      () => {
        const sprite = new Sprite({ texture: rig.ghost, anchor: { x: 0.5, y: 0.9 }, tint: WARM });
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

  /** A hit landed on this fighter: two frames of white, then back. */
  hit(): void {
    this.flash = 1;
  }

  update(p: FighterPose): void {
    const speed = Math.hypot(p.vx, p.vy);
    const ratio = Math.min(1, speed / p.maxSpeed);
    this.smoothedSpeed += (ratio - this.smoothedSpeed) * Math.min(1, p.dtS * 14);
    const s = this.smoothedSpeed;
    // Face the aim; seen from behind when aiming up the screen.
    const aim = p.swing ? p.swingAim : p.aim;
    const cosA = Math.cos(aim);
    if (Math.abs(cosA) > 0.15) this.face = cosA >= 0 ? 1 : -1;
    const back = Math.sin(aim) < -0.45;

    // Walk cycle: legs swing, body bobs twice per cycle, leans into velocity.
    this.walkPhase += (speed / STRIDE) * Math.PI * p.dtS;
    const swing = Math.sin(this.walkPhase) * 0.55 * s;
    this.legFront.rotation = swing;
    this.legBack.rotation = -swing;
    const bob = Math.abs(Math.sin(this.walkPhase)) * 2.2 * s;
    const breathe = Math.sin(p.timeS * 2.4) * (1 - s);
    this.torso.scale.set(1, 1 + 0.02 * breathe);
    this.head.position.set(0, -50 - bob + breathe * 0.4);
    const wobble = p.staggered ? Math.sin(p.timeS * 38) * 0.12 : 0;
    this.lean.rotation = (p.vx / Math.max(1, p.maxSpeed)) * 0.12 * this.face + wobble;
    this.lean.position.set(0, -bob);
    // Dash: stretch along the run, squash on landing.
    this.lean.scale.set(p.dashing ? 1.12 : 1, p.dashing ? 0.9 : 1);
    this.body.scale.set(this.face * RIG, RIG);
    // Launched: lifted off the ground and tumbling back from the blow, shadow left below.
    const lift = Math.min(34, Math.max(0, (p.knock - 260) / 12));
    if (lift > 0) this.lean.rotation -= this.face * Math.min(0.9, p.knock / 1000);
    this.body.position.set(p.x, p.y - lift);
    this.body.zIndex = p.y;

    this.hood.texture = back ? this.art.hoodBack : this.art.hood;
    this.eyes.visible = !back && !this.downed;
    this.eyes.position.set(4, 0.5);
    this.eyes.alpha = p.staggered ? 0.35 : 0.85 + 0.15 * Math.sin(p.timeS * 3.1);
    // From behind, the weapon arm is behind the body and the cape covers it.
    this.lean.setChildIndex(this.armFront, back ? 0 : this.lean.children.length - 1);

    const ox = p.x;
    const oy = p.y - CHEST - bob * RIG - lift;
    this.orbPosition.x = ox;
    this.orbPosition.y = oy;
    this.lightPool.position.set(p.x, p.y + 2);
    this.lightPool.alpha = 0.3 + 0.04 * Math.sin(p.timeS * 2.1) + 0.06 * s;
    this.shadow.position.set(p.x, p.y + 3);
    this.shadow.scale.set(1.05 - 0.05 * (bob / 2.2));
    this.ringHolder.position.set(p.x, p.y + 2);
    this.ring.rotation += p.dtS * (0.5 + 1.5 * s);
    this.halo.position.set(ox, oy);
    this.halo.alpha = 0.3 + 0.1 * s + p.castGlow * 0.5 + (p.dashing ? 0.2 : 0);

    this.cape.update(
      p.x - this.face * 2 * RIG,
      p.y - (41 + bob) * RIG - lift,
      p.dtS,
      p.timeS,
      back ? p.y + 0.5 : p.y - 0.5,
    );
    this.updateWeapon(p, ox, oy);
    this.updateFlash(p);

    this.stepped = false;
    if (!p.dashing && speed > 40) {
      this.strideLeft -= speed * p.dtS;
      if (this.strideLeft <= 0) {
        this.strideLeft += STRIDE;
        this.stepped = true;
      }
    }
    this.updateTrail(p, speed);
  }

  private updateWeapon(p: FighterPose, ox: number, oy: number): void {
    let reach: number;
    if (p.guarding) {
      // Blade held across the body, guard arc up in front.
      this.bladeAngle = p.aim - (Math.PI / 2) * this.face;
      reach = 14;
    } else {
      reach = p.swing && !this.staff ? this.swingBlade(p) : this.idleBlade(p) - p.recoil * 10;
    }
    this.guard.visible = p.guarding;
    if (p.guarding) {
      this.guard.position.set(ox, oy);
      this.guard.rotation = p.aim;
      this.guard.alpha = 0.45 + 0.15 * Math.sin(p.timeS * 12);
    }
    // Lunge the body into the swing while the blade is out.
    const lunge = p.swing && reach > BLADE_DISTANCE ? (reach - BLADE_DISTANCE) * 0.35 : 0;
    this.body.position.x += Math.cos(p.swingAim) * lunge;
    this.body.position.y += Math.sin(p.swingAim) * lunge * 0.6;
    // The front arm points at the blade; the blade starts where the hand is.
    const sx = ox + SHOULDER_X * RIG * this.face + Math.cos(p.swingAim) * lunge;
    const sy = oy + SHOULDER_Y * RIG + CHEST + Math.sin(p.swingAim) * lunge * 0.6;
    const local = this.face > 0 ? this.bladeAngle : Math.PI - this.bladeAngle;
    this.armFront.rotation = local - Math.PI / 2;
    this.armFront.position.set(SHOULDER_X, SHOULDER_Y);
    this.armBack.position.set(-SHOULDER_X + 1, SHOULDER_Y + 1);
    this.armBack.rotation = -this.legFront.rotation * 0.6 + 0.2;
    const hand = Math.max(10, reach - 14);
    const hover = p.swing || p.guarding ? 0 : Math.sin(p.timeS * 5.3) * 1.2;
    this.blade.position.set(
      sx + Math.cos(this.bladeAngle) * (hand + hover),
      sy + Math.sin(this.bladeAngle) * (hand + hover) * 0.92,
    );
    this.blade.rotation = this.bladeAngle;
    const out = p.swing ? Math.max(0, (reach - BLADE_DISTANCE) / 16) : 0;
    this.blade.scale.set(1 + out * (p.swing?.heavy ? 0.7 : 0.45), 1 + out * 0.3);
    if (this.staff) this.blade.scale.set(1);
  }

  /** Tint can only darken, so the hit flash is a white additive silhouette over the body. */
  private updateFlash(p: FighterPose): void {
    this.lean.alpha = this.downed ? 0.55 : 1;
    this.flashGhost.visible = this.flash > 0;
    if (this.flash <= 0) return;
    this.flashGhost.position.set(p.x, p.y);
    this.flashGhost.alpha = Math.min(1, this.flash * 1.4);
    this.flash = Math.max(0, this.flash - p.dtS * 7);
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
   * Returns the blade's distance from the shoulder.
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

  /**
   * Knocked out (Battleground): the fighter slumps on its side, the eyes go dark, the blade
   * fades; called after update so it overrides the frame's pose.
   */
  setDowned(downed: boolean): void {
    this.downed = downed;
    this.ringHolder.alpha = downed ? 0.15 : 1;
    this.blade.visible = !downed;
    this.cape.visible = !downed;
    if (downed) {
      this.lean.rotation = Math.PI / 2 - 0.15;
      this.lean.position.set(-10, 8);
      this.halo.alpha = 0;
      this.lightPool.alpha = 0.05;
      this.eyes.visible = false;
      this.guard.visible = false;
    }
  }

  destroy(): void {
    for (const a of this.trail) this.trailPool.release(a);
    this.trail.length = 0;
    this.cape.destroy();
    for (const obj of [
      this.lightPool,
      this.shadow,
      this.ringHolder,
      this.body,
      this.halo,
      this.guard,
      this.blade,
      this.flashGhost,
    ]) {
      obj.destroy({ children: true });
    }
  }

  private updateTrail(p: FighterPose, speed: number): void {
    this.trailTimer -= p.dtS;
    if (speed > TRAIL_MIN_SPEED && this.trailTimer <= 0) {
      this.trailTimer = p.dashing ? TRAIL_INTERVAL_S * 0.4 : TRAIL_INTERVAL_S;
      const a = this.trailPool.acquire();
      a.age = 0;
      a.sprite.position.set(p.x, p.y);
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
      a.sprite.alpha = (p.dashing ? 0.45 : 0.25) * (1 - t) * (1 - t);
      a.sprite.scale.set(1 - 0.2 * t);
    }
  }
}
