/**
 * Draws the simulation: reads world state (never writes it), interpolates between ticks, turns sim
 * events into effects, follows the local fighter with the camera (look-ahead, shake, zoom punch)
 * and keeps the view fixed at 1920x1080 world units.
 */

import type { Texture } from 'pixi.js';
import { TEAM_STYLES } from '../config/colors';
import { VIEW_HEIGHT, VIEW_WIDTH } from '../config/constants';
import type { QualityTier } from '../config/quality';
import { UI_FONT } from '../config/fonts';
import { Element } from '../content/elements';
import { TUNING } from '../content/tuning';
import { angleToRadians } from '../core/dmath';
import type { TouchJoystick } from '../input/touchJoystick';
import type { InputDevice } from '../input/types';
import { EventFlag, SimEventType, type SimEvent } from '../sim/events';
import type { World } from '../sim/world';
import { bakeDummy } from './bake/dummy';
import { bakeEnemyArt, type EnemyArt } from './bake/enemies';
import { ActorViews } from './actorViews';
import { ArenaBackdrop } from './arenaBackdrop';
import { arenaFeedback } from './arenaFeedback';
import { HazardView } from './hazardView';
import { bakeFx, type FxAtlas } from './bake/fx';
import { bakeSpellArt, type SpellArt } from './bake/spellArt';
import { bakeRig, type RigArt } from './bake/rig';
import { bakeSprites, type SpriteAtlas } from './bake/sprites';
import { Camera } from './camera';
import { FighterBars } from './fighterBars';
import { FighterView, type FighterPose } from './fighterView';
import { ScreenFrame } from './frame';
import { DamageNumbers } from './fx/damageNumbers';
import { FxDirector } from './fx/effects';
import { InterpolationBuffer } from './interpolation';
import { fillPose } from './pose';
import type { RenderApp } from './renderApp';
import { Shake } from './shake';
import { SpellHud, type SpellHudState } from './spellHud';
import { SpellPresenter, type AimState } from './spellPresenter';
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
  /** Spell bar or spell buttons. */
  hud: SpellHudState;
  /** Touch spell aiming, for the ground indicator. */
  aim: AimState | null;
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
  private readonly rig: RigArt;
  readonly fx: FxAtlas;
  readonly effects: FxDirector;
  readonly spellArt: SpellArt;
  readonly spells: SpellPresenter;
  private readonly spellHud: SpellHud;
  /** Weapon each fighter view shows, to swap blade and staff when the loadout changes. */
  private readonly shownWeapon: string[];
  /** Interpolated feet of each fighter this frame (reused objects) and whether it is present. */
  private readonly fighterFeet: { x: number; y: number }[];
  private readonly feetShown: boolean[];
  private readonly bars: FighterBars;
  /** Player slot whose fighter the camera follows. */
  localSlot = 0;
  /** Called when a fighter's foot lands, with its screen x in CSS px (footstep sounds). */
  onFootstep: ((screenX: number) => void) | null = null;
  private readonly render: RenderApp;
  private readonly world: World;
  private readonly fighters: (FighterView | null)[];
  private readonly actorViews: ActorViews;
  private readonly backdrop: ArenaBackdrop;
  readonly hazards: HazardView;
  readonly enemyArt: EnemyArt;
  private timeS = 0;
  private dtS = 0;
  /** Red edge flash when the local fighter is hurt, 0..1. */
  hurtFlash = 0;
  private readonly dummyTexture: Texture;
  private readonly numbers: DamageNumbers;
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
    recoil: 0,
    castGlow: 0,
    guarding: false,
    staggered: false,
    knock: 0,
  };
  private readonly swingTiming = { startup: 0, active: 0, recovery: 0, heavy: false };

  constructor(render: RenderApp, world: World, floorResolution: number, tier: QualityTier) {
    this.render = render;
    this.world = world;
    const { layers } = render;
    const arena = world.arena;
    this.atlas = bakeSprites();
    this.rig = bakeRig();
    this.fx = bakeFx();
    this.dummyTexture = bakeDummy();

    this.fighters = Array.from({ length: world.playerActor.length }, () => null);
    this.effects = new FxDirector(layers, this.fx, this.atlas.softDot, tier, this.shake);
    this.numbers = new DamageNumbers(layers.worldUi, this.fx.digits);
    this.bars = new FighterBars(layers.worldUi, world.playerActor.length);
    this.frame = new ScreenFrame(layers.screen, this.atlas.vignette);
    this.touchHud = new TouchHud(this.atlas, this.fx, layers.hud);
    this.interpolation = new InterpolationBuffer(world.actors.capacity);
    this.spellArt = bakeSpellArt();
    this.spells = new SpellPresenter(
      world,
      layers,
      this.fx,
      this.spellArt,
      this.atlas.softDot,
      tier,
      this.shake,
      UI_FONT,
    );
    this.spellHud = new SpellHud(layers.hud, this.atlas.softDot, UI_FONT);
    this.shownWeapon = Array.from({ length: world.playerActor.length }, () => '');
    this.fighterFeet = Array.from({ length: world.playerActor.length }, () => ({ x: 0, y: 0 }));
    this.feetShown = Array.from({ length: world.playerActor.length }, () => false);
    this.enemyArt = bakeEnemyArt();
    this.backdrop = new ArenaBackdrop(
      layers,
      floorResolution,
      this.atlas.softDot,
      this.enemyArt,
      this.spells.ambient,
    );
    this.backdrop.sync(arena);
    this.actorViews = new ActorViews(
      world.actors.capacity,
      layers,
      this.dummyTexture,
      this.atlas.shadow,
      this.spellArt.iceShell,
      this.enemyArt,
    );
    this.hazards = new HazardView(world.zones.capacity, layers, this.enemyArt);
  }

  /** Live particles across all effect systems (debug overlay, tests). */
  get particleCount(): number {
    return this.effects.particleCount + this.spells.particleCount;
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
        // Bolts show their own projectile; only blades leave a smear.
        if (attack && attack.shape.kind === 'bolt') break;
        const radians = angleToRadians(e.angle);
        this.effects.swing(e.x, e.y - SWING_HEIGHT, radians, e.amount, attack?.heavy ?? false);
        break;
      }
      case SimEventType.Hit: {
        const physical = e.element === Element.Physical || e.element === Element.Arcane;
        if (physical) {
          this.effects.impact(
            e.x,
            e.y - SWING_HEIGHT,
            angleToRadians(e.angle),
            heavy,
            (e.flags & EventFlag.Kill) !== 0,
          );
        }
        const tint = SpellPresenter.numberTint(e.element, heavy);
        this.numbers.show(e.target, e.amount, a.x[e.target], a.y[e.target] - 96, heavy, tint);
        this.actorViews.hit(e.target, angleToRadians(e.angle), heavy || !physical);
        for (let s = 0; s < this.fighters.length; s++)
          if (this.world.playerActor[s] === e.target) this.fighters[s]?.hit();
        if (this.world.playerActor[this.localSlot] === e.target) this.hurt(e.amount);
        this.spells.handleEvent(e);
        break;
      }
      case SimEventType.Dot:
        this.numbers.show(e.target, e.amount, a.x[e.target], a.y[e.target] - 96, false, 0xffa25a);
        break;
      case SimEventType.DashStart:
        this.effects.dash(e.x, e.y, angleToRadians(e.angle));
        break;
      default:
        if (!arenaFeedback(this, e)) this.spells.handleEvent(e);
        break;
    }
  }

  /** The local fighter took damage: shake and a red edge flash (the HUD reads hurtFlash). */
  private hurt(amount: number): void {
    this.shake.add(Math.min(0.5, 0.15 + amount / 60));
    this.hurtFlash = 1;
  }

  /** Updates every display object for this frame; the caller then renders the stage. */
  draw(ctx: FrameContext): void {
    const dtS = Math.min(0.1, ctx.frameMs / 1000);
    const timeS = ctx.nowMs / 1000;
    this.timeS = timeS;
    this.dtS = dtS;
    this.drawFighters(ctx, timeS, dtS);
    this.bars.update(this.world, this.localSlot, this.fighterFeet, this.feetShown, dtS);
    this.actorViews.update(this.world, this.interpolation, this.spells, ctx.alpha, timeS, dtS);
    this.backdrop.sync(this.world.arena);
    if (this.fighters[this.localSlot]) this.updateCamera(ctx, dtS);
    this.shake.update(dtS);
    this.applyCamera();

    this.effects.update(dtS);
    this.hazards.update(this.world, ctx.alpha, timeS, dtS);
    this.spells.draw(
      ctx.alpha,
      timeS,
      dtS,
      this.feetOf,
      this.localSlot,
      ctx.device === 'touch' ? ctx.aim : null,
    );
    this.numbers.update(dtS);
    this.hurtFlash = Math.max(0, this.hurtFlash - dtS * 2.5);
    this.spellHud.update(ctx.hud, this.fit.screenW, this.fit.screenH, dtS);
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

  private readonly feetOf = (slot: number): { x: number; y: number } | null =>
    this.feetShown[slot] ? this.fighterFeet[slot] : null;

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
      this.feetShown[slot] = false;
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
          this.rig,
          this.render.layers,
          TEAM_STYLES[slot]?.color ?? 0xffffff,
        );
        this.fighters[slot] = view;
      }
      const weapon = this.world.playerWeapon[slot];
      if (this.shownWeapon[slot] !== weapon.id) {
        this.shownWeapon[slot] = weapon.id;
        view.setWeapon(
          weapon.combo[0].shape.kind === 'bolt' ? this.spellArt.staff : null,
          this.atlas.blade,
        );
      }
      const x = this.interpolation.x(a, i, ctx.alpha);
      const y = this.interpolation.y(a, i, ctx.alpha);
      fillPose(this.world, slot, i, x, y, timeS, dtS, ctx.alpha, this.pose, this.swingTiming);
      view.update(this.pose);
      view.setDowned(a.hp[i] <= 0);
      this.fighterFeet[slot].x = x;
      this.fighterFeet[slot].y = y;
      this.feetShown[slot] = true;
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
    let tx = this.localGround.x + Math.cos(aim) * lead;
    let ty = this.localGround.y + Math.sin(aim) * lead;
    // A boss pulls the camera a third of the way toward it, so both stay in view.
    const boss = this.world.run.boss;
    if (boss >= 0 && a.alive[boss] === 1) {
      tx += (a.x[boss] - tx) * cam.bossPull;
      ty += (a.y[boss] - ty) * cam.bossPull;
    }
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
    this.backdrop.update(
      this.timeS,
      this.dtS,
      this.world.hitStop > 0,
      left,
      top,
      VIEW_WIDTH + 128,
      VIEW_HEIGHT + 128,
    );
  }
}
