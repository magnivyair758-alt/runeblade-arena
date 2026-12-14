/**
 * Draws the simulation: reads world state (never writes it), interpolates between ticks, turns sim
 * events into effects, follows the local fighter with the camera (look-ahead, shake, zoom punch)
 * and keeps the view fixed at 1920x1080 world units.
 */

import { Sprite, type Texture } from 'pixi.js';
import { TEAM_STYLES } from '../config/colors';
import { VIEW_HEIGHT, VIEW_WIDTH } from '../config/constants';
import type { QualityTier } from '../config/quality';
import { TUNING } from '../content/tuning';
import { angleToRadians } from '../core/dmath';
import type { TouchJoystick } from '../input/touchJoystick';
import type { InputDevice } from '../input/types';
import { Action, ActorKind } from '../sim/actors';
import { EventFlag, SimEventType, type SimEvent } from '../sim/events';
import type { World } from '../sim/world';
import { AmbientMotes } from './ambient';
import { bakeDummy } from './bake/dummy';
import { bakeArenaFloor } from './bake/floor';
import { bakeFx, type FxAtlas } from './bake/fx';
import { bakeSprites, type SpriteAtlas } from './bake/sprites';
import { Camera } from './camera';
import { DummyView } from './dummyView';
import { FighterView, type FighterPose } from './fighterView';
import { ScreenFrame } from './frame';
import { DamageNumbers } from './fx/damageNumbers';
import { FxDirector } from './fx/effects';
import { InterpolationBuffer } from './interpolation';
import type { RenderApp } from './renderApp';
import { Shake } from './shake';
import { TouchHud, type TouchButtonsView } from './touchHud';
import { createViewportFit, fitView } from './viewport';

export interface ScreenPoint {
  x: number;
  y: number;
}

export interface FrameContext {
  /** Interpolation factor between the last two ticks. */
  alpha: number;
  nowMs: number;
  frameMs: number;
  device: InputDevice;
  joystick: TouchJoystick;
  buttons: TouchButtonsView;
  /** Mouse position in CSS px when the mouse is the aiming device, else null. */
  mouse: ScreenPoint | null;
}

/** Look-ahead distance used when the aim has no point (stick, touch), in world units. */
const DEFAULT_AIM_DISTANCE = 520;
/** Height of a fighter's swing above its feet, for effects. */
const SWING_HEIGHT = 26;

export class GameRenderer {
  readonly fit = createViewportFit();
  readonly camera = new Camera();
  readonly shake = new Shake();
  readonly interpolation: InterpolationBuffer;
  readonly atlas: SpriteAtlas;
  readonly fx: FxAtlas;
  readonly effects: FxDirector;
  /** Player slot whose fighter the camera follows. */
  localSlot = 0;
  /** Called when a fighter's foot lands, with its screen x in CSS px (footstep sounds). */
  onFootstep: ((screenX: number) => void) | null = null;
  private readonly render: RenderApp;
  private readonly world: World;
  private readonly floorSprites: Sprite[] = [];
  private readonly sigil: Sprite;
  private readonly fighters: (FighterView | null)[];
  private readonly dummies: (DummyView | null)[];
  private readonly dummyTexture: Texture;
  private readonly numbers: DamageNumbers;
  private readonly motes: AmbientMotes;
  private readonly frame: ScreenFrame;
  private readonly touchHud: TouchHud;
  private cameraPlaced = false;
  private readonly localGround = { x: 0, y: 0 };
  private readonly localOrb = { x: 0, y: 0 };
  private readonly scratch = { x: 0, y: 0 };
  private readonly pose: FighterPose = {
    x: 0,
    y: 0,
    vx: 0,
    vy: 0,
    aim: 0,
    timeS: 0,
    dtS: 0,
    maxSpeed: TUNING.fighter.moveSpeed,
    swing: null,
    swingAim: 0,
    swingTicks: 0,
    comboStep: 0,
    dashing: false,
  };
  private readonly swingTiming = { startup: 0, active: 0, recovery: 0, heavy: false };

  constructor(render: RenderApp, world: World, floorResolution: number, tier: QualityTier) {
    this.render = render;
    this.world = world;
    const { layers } = render;
    const arena = world.arena;
    this.atlas = bakeSprites();
    this.fx = bakeFx();
    this.dummyTexture = bakeDummy();

    const floor = bakeArenaFloor(arena, floorResolution);
    for (const chunk of floor.chunks) {
      const sprite = new Sprite(chunk.texture);
      sprite.position.set(chunk.x, chunk.y);
      layers.floor.addChild(sprite);
      this.floorSprites.push(sprite);
    }
    this.sigil = new Sprite({ texture: floor.sigilGlow, anchor: 0.5, tint: arena.palette.rune });
    this.sigil.blendMode = 'add';
    this.sigil.position.set(arena.width / 2, arena.height / 2);
    layers.groundGlow.addChildAt(this.sigil, 0);

    this.fighters = Array.from({ length: world.playerActor.length }, () => null);
    this.dummies = Array.from({ length: world.actors.capacity }, () => null);
    this.motes = new AmbientMotes(
      layers.fxAdd,
      this.atlas.softDot,
      arena.palette.mote,
      { x: 0, y: 0, width: arena.width, height: arena.height },
      48,
      arena.artSeed ^ 0x707e,
    );
    this.effects = new FxDirector(layers, this.fx, this.atlas.softDot, tier, this.shake);
    this.numbers = new DamageNumbers(layers.worldUi, this.fx.digits);
    this.frame = new ScreenFrame(layers.screen, this.atlas.vignette);
    this.touchHud = new TouchHud(this.atlas, this.fx, layers.hud);
    this.interpolation = new InterpolationBuffer(world.actors.capacity);
  }

  /** Live particles across all effect systems (debug overlay, tests). */
  get particleCount(): number {
    return this.effects.particleCount;
  }

  /** Fits the view to a new screen size (CSS px). */
  layout(screenW: number, screenH: number): void {
    fitView(screenW, screenH, VIEW_WIDTH, VIEW_HEIGHT, this.fit);
    const { arena } = this.world;
    this.camera.setLimits(
      -arena.wall,
      -arena.wall,
      arena.width + arena.wall,
      arena.height + arena.wall,
      VIEW_WIDTH,
      VIEW_HEIGHT,
    );
    this.frame.layout(this.fit);
  }

  /** Feedback for one simulation event; called for every event right after its tick. */
  handleEvent(e: SimEvent): void {
    const a = this.world.actors;
    const heavy = (e.flags & EventFlag.Heavy) !== 0;
    switch (e.type) {
      case SimEventType.Swing: {
        const weapon = this.world.playerWeapon[a.team[e.actor]] as
          (typeof this.world.playerWeapon)[number] | undefined;
        const attack = weapon?.combo[e.amount];
        const radians = angleToRadians(e.angle);
        this.effects.swing(e.x, e.y - SWING_HEIGHT, radians, e.amount, attack?.heavy ?? false);
        break;
      }
      case SimEventType.Hit:
        this.effects.impact(
          e.x,
          e.y - SWING_HEIGHT,
          angleToRadians(e.angle),
          heavy,
          (e.flags & EventFlag.Kill) !== 0,
        );
        this.numbers.show(e.target, e.amount, a.x[e.target], a.y[e.target] - 96, heavy);
        this.dummies[e.target]?.hit(angleToRadians(e.angle), heavy);
        break;
      case SimEventType.DashStart:
        this.effects.dash(e.x, e.y, angleToRadians(e.angle));
        break;
      default:
        break;
    }
  }

  /** Updates every display object for this frame; the caller then renders the stage. */
  draw(ctx: FrameContext): void {
    const dtS = Math.min(0.1, ctx.frameMs / 1000);
    const timeS = ctx.nowMs / 1000;
    this.drawFighters(ctx, timeS, dtS);
    this.drawDummies(ctx.alpha, dtS);
    if (this.fighters[this.localSlot]) this.updateCamera(ctx, dtS);
    this.shake.update(dtS);
    this.applyCamera();

    this.sigil.alpha = 0.62 + 0.14 * Math.sin(timeS * 1.3);
    this.motes.update(timeS, dtS);
    this.effects.update(dtS);
    this.numbers.update(dtS);
    this.touchHud.update(
      ctx.joystick,
      ctx.buttons,
      ctx.device === 'touch',
      ctx.nowMs,
      TUNING.input.touchFadeS,
      this.fit.screenW,
      this.fit.screenH,
    );
  }

  /** Screen position (CSS px) of the local fighter's orb: the origin of mouse aiming. */
  localAimOrigin(out: ScreenPoint): ScreenPoint | null {
    if (!this.fighters[this.localSlot]) return null;
    return this.worldToScreen(this.localOrb.x, this.localOrb.y, out);
  }

  worldToScreen(x: number, y: number, out: ScreenPoint): ScreenPoint {
    const f = this.fit;
    const k = f.scale * (1 + this.shake.zoom);
    out.x = f.viewX + f.viewW / 2 + (x - this.camera.x) * k;
    out.y = f.viewY + f.viewH / 2 + (y - this.camera.y) * k;
    return out;
  }

  screenToWorld(x: number, y: number, out: ScreenPoint): ScreenPoint {
    const f = this.fit;
    const k = f.scale * (1 + this.shake.zoom);
    out.x = this.camera.x + (x - f.viewX - f.viewW / 2) / k;
    out.y = this.camera.y + (y - f.viewY - f.viewH / 2) / k;
    return out;
  }

  private drawFighters(ctx: FrameContext, timeS: number, dtS: number): void {
    const a = this.world.actors;
    for (let slot = 0; slot < this.fighters.length; slot++) {
      const i = this.world.playerActor[slot];
      let view = this.fighters[slot];
      if (i < 0 || a.alive[i] !== 1) {
        if (view) {
          view.destroy();
          this.fighters[slot] = null;
        }
        continue;
      }
      if (!view) {
        view = new FighterView(
          this.atlas,
          this.render.layers,
          TEAM_STYLES[slot]?.color ?? 0xffffff,
        );
        this.fighters[slot] = view;
      }
      const x = this.interpolation.x(a, i, ctx.alpha);
      const y = this.interpolation.y(a, i, ctx.alpha);
      this.fillPose(slot, i, x, y, timeS, dtS, ctx.alpha);
      view.update(this.pose);
      if (view.stepped) {
        this.effects.footstep(x, y);
        if (this.onFootstep) this.onFootstep(this.worldToScreen(x, y, this.scratch).x);
      }
      if (slot === this.localSlot) {
        this.localGround.x = x;
        this.localGround.y = y;
        this.localOrb.x = view.orbPosition.x;
        this.localOrb.y = view.orbPosition.y;
      }
    }
  }

  private drawDummies(alpha: number, dtS: number): void {
    const a = this.world.actors;
    for (let i = 0; i < a.highWater; i++) {
      let view = this.dummies[i];
      if (a.alive[i] !== 1 || a.kind[i] !== ActorKind.Dummy) {
        if (view) {
          view.destroy();
          this.dummies[i] = null;
        }
        continue;
      }
      if (!view) {
        view = new DummyView(this.dummyTexture, this.atlas.shadow, this.render.layers);
        this.dummies[i] = view;
      }
      view.update(this.interpolation.x(a, i, alpha), this.interpolation.y(a, i, alpha), dtS);
    }
  }

  private fillPose(
    slot: number,
    i: number,
    x: number,
    y: number,
    timeS: number,
    dtS: number,
    alpha: number,
  ): void {
    const a = this.world.actors;
    const p = this.pose;
    p.x = x;
    p.y = y;
    p.vx = a.vx[i];
    p.vy = a.vy[i];
    p.aim = angleToRadians(a.aim[i]);
    p.timeS = timeS;
    p.dtS = dtS;
    p.dashing = a.action[i] === Action.Dash;
    p.swing = null;
    if (a.action[i] === Action.Attack) {
      const attack = this.world.playerWeapon[slot].combo[a.comboStep[i]];
      const t = this.swingTiming;
      t.startup = attack.startup;
      t.active = attack.active;
      t.recovery = attack.recovery;
      t.heavy = attack.heavy;
      p.swing = t;
      p.swingAim = angleToRadians(a.actionAim[i]);
      // Frozen during hit-stop, the swing holds its pose instead of sliding on.
      const frozen = this.world.hitStop > 0 || a.freeze[i] > 0;
      p.swingTicks = a.actionTick[i] + (frozen ? 0 : alpha);
      p.comboStep = a.comboStep[i];
    }
  }

  private updateCamera(ctx: FrameContext, dtS: number): void {
    const a = this.world.actors;
    const i = this.world.playerActor[this.localSlot];
    const aim = angleToRadians(a.aim[i]);
    let distance = DEFAULT_AIM_DISTANCE;
    if (ctx.mouse) {
      const m = this.screenToWorld(ctx.mouse.x, ctx.mouse.y, this.scratch);
      distance = Math.hypot(m.x - this.localOrb.x, m.y - this.localOrb.y);
    }
    const cam = TUNING.camera;
    const lead = Math.min(cam.lookAheadMax, distance * cam.lookAhead);
    const tx = this.localGround.x + Math.cos(aim) * lead;
    const ty = this.localGround.y + Math.sin(aim) * lead;
    if (!this.cameraPlaced) {
      this.camera.snap(tx, ty);
      this.cameraPlaced = true;
    } else {
      this.camera.follow(tx, ty, cam.followOmega, dtS);
    }
  }

  private applyCamera(): void {
    const f = this.fit;
    const world = this.render.layers.world;
    // Pivot on the camera point so roll and zoom turn around the centre of the view.
    world.pivot.set(this.camera.x + this.shake.offsetX, this.camera.y + this.shake.offsetY);
    world.position.set(f.viewX + f.viewW / 2, f.viewY + f.viewH / 2);
    world.scale.set(f.scale * (1 + this.shake.zoom));
    world.rotation = this.shake.roll;
    const left = this.camera.x - VIEW_WIDTH / 2 - 64;
    const top = this.camera.y - VIEW_HEIGHT / 2 - 64;
    const w = VIEW_WIDTH + 128;
    const h = VIEW_HEIGHT + 128;
    for (const s of this.floorSprites) {
      s.visible = s.x < left + w && s.x + s.width > left && s.y < top + h && s.y + s.height > top;
    }
  }
}
