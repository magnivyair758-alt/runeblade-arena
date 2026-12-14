/**
 * Draws the simulation: reads world state (never writes it), interpolates between ticks, turns sim
 * events into effects, follows the local fighter with the camera (look-ahead, shake, zoom punch)
 * and keeps the view fixed at 1920x1080 world units.
 */

import { Sprite, type Texture } from 'pixi.js';
import { TEAM_STYLES } from '../config/colors';
import { VIEW_HEIGHT, VIEW_WIDTH } from '../config/constants';
import type { QualityTier } from '../config/quality';
import { UI_FONT } from '../config/fonts';
import { Element } from '../content/elements';
import { TUNING } from '../content/tuning';
import { angleToRadians } from '../core/dmath';
import type { TouchJoystick } from '../input/touchJoystick';
import type { InputDevice } from '../input/types';
import { ActorKind } from '../sim/actors';
import { EventFlag, SimEventType, type SimEvent } from '../sim/events';
import type { World } from '../sim/world';
import { AmbientMotes } from './ambient';
import { bakeDummy } from './bake/dummy';
import { bakeArenaFloor } from './bake/floor';
import { bakeFx, type FxAtlas } from './bake/fx';
import { bakeSpellArt, type SpellArt } from './bake/spellArt';
import { bakeSprites, type SpriteAtlas } from './bake/sprites';
import { Camera } from './camera';
import { DummyView } from './dummyView';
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
    recoil: 0,
    castGlow: 0,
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
        this.dummies[e.target]?.hit(angleToRadians(e.angle), heavy || !physical);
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
        this.spells.handleEvent(e);
        break;
    }
  }

  /** Updates every display object for this frame; the caller then renders the stage. */
  draw(ctx: FrameContext): void {
    const dtS = Math.min(0.1, ctx.frameMs / 1000);
    const timeS = ctx.nowMs / 1000;
    this.drawFighters(ctx, timeS, dtS);
    this.drawDummies(ctx.alpha, timeS, dtS);
    if (this.fighters[this.localSlot]) this.updateCamera(ctx, dtS);
    this.shake.update(dtS);
    this.applyCamera();

    this.sigil.alpha = 0.62 + 0.14 * Math.sin(timeS * 1.3);
    this.motes.update(timeS, dtS);
    this.effects.update(dtS);
    this.spells.draw(
      ctx.alpha,
      timeS,
      dtS,
      this.feetOf,
      this.localSlot,
      ctx.device === 'touch' ? ctx.aim : null,
    );
    this.numbers.update(dtS);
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

  private drawDummies(alpha: number, timeS: number, dtS: number): void {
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
        view = new DummyView(
          this.dummyTexture,
          this.atlas.shadow,
          this.render.layers,
          this.spellArt.iceShell,
        );
        this.dummies[i] = view;
      }
      const x = this.interpolation.x(a, i, alpha);
      const y = this.interpolation.y(a, i, alpha);
      this.spells.dressDummy(view, a, i, x, y, this.world.hitStop > 0, timeS, dtS);
      view.update(x, y, dtS);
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
