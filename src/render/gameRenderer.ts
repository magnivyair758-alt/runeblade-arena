/**
 * Draws the simulation: reads world state (never writes it), interpolates between ticks, follows
 * the local fighter with the camera and keeps the view fixed at 1920x1080 world units.
 */

import { Sprite } from 'pixi.js';
import { TEAM_STYLES } from '../config/colors';
import { VIEW_HEIGHT, VIEW_WIDTH } from '../config/constants';
import { TUNING } from '../content/tuning';
import { angleToRadians } from '../core/dmath';
import type { TouchJoystick } from '../input/touchJoystick';
import type { InputDevice } from '../input/types';
import type { World } from '../sim/world';
import { AmbientMotes } from './ambient';
import { bakeArenaFloor } from './bake/floor';
import { bakeSprites, type SpriteAtlas } from './bake/sprites';
import { Camera } from './camera';
import { FighterView } from './fighterView';
import { ScreenFrame } from './frame';
import { InterpolationBuffer } from './interpolation';
import type { RenderApp } from './renderApp';
import { TouchHud } from './touchHud';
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
  /** Mouse position in CSS px when the mouse is the aiming device, else null. */
  mouse: ScreenPoint | null;
}

/** Look-ahead distance used when the aim has no point (stick, touch), in world units. */
const DEFAULT_AIM_DISTANCE = 520;

export class GameRenderer {
  readonly fit = createViewportFit();
  readonly camera = new Camera();
  readonly interpolation: InterpolationBuffer;
  readonly atlas: SpriteAtlas;
  /** Player slot whose fighter the camera follows. */
  localSlot = 0;
  private readonly render: RenderApp;
  private readonly world: World;
  private readonly floorSprites: Sprite[] = [];
  private readonly sigil: Sprite;
  private readonly fighters: (FighterView | null)[];
  private readonly motes: AmbientMotes;
  private readonly frame: ScreenFrame;
  private readonly touchHud: TouchHud;
  private cameraPlaced = false;
  private readonly localGround = { x: 0, y: 0 };
  private readonly localOrb = { x: 0, y: 0 };

  constructor(render: RenderApp, world: World, floorResolution: number) {
    this.render = render;
    this.world = world;
    const { layers } = render;
    const arena = world.arena;
    this.atlas = bakeSprites();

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
    this.motes = new AmbientMotes(
      layers.fxAdd,
      this.atlas.softDot,
      arena.palette.mote,
      { x: 0, y: 0, width: arena.width, height: arena.height },
      48,
      arena.artSeed ^ 0x707e,
    );
    this.frame = new ScreenFrame(layers.screen, this.atlas.vignette);
    this.touchHud = new TouchHud(this.atlas, layers.hud);
    this.interpolation = new InterpolationBuffer(world.actors.capacity);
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

  /** Updates every display object for this frame; the caller then renders the stage. */
  draw(ctx: FrameContext): void {
    const dtS = Math.min(0.1, ctx.frameMs / 1000);
    const timeS = ctx.nowMs / 1000;
    const a = this.world.actors;
    const interp = this.interpolation;
    let localFound = false;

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
      const x = interp.x(a, i, ctx.alpha);
      const y = interp.y(a, i, ctx.alpha);
      view.update({
        x,
        y,
        vx: a.vx[i],
        vy: a.vy[i],
        aim: angleToRadians(a.aim[i]),
        timeS,
        dtS,
        maxSpeed: TUNING.fighter.moveSpeed,
      });
      if (slot === this.localSlot) {
        localFound = true;
        this.localGround.x = x;
        this.localGround.y = y;
        this.localOrb.x = view.orbPosition.x;
        this.localOrb.y = view.orbPosition.y;
      }
    }

    if (localFound) this.updateCamera(ctx, dtS);
    this.applyCamera();

    this.sigil.alpha = 0.62 + 0.14 * Math.sin(timeS * 1.3);
    this.motes.update(timeS, dtS);
    this.touchHud.update(
      ctx.joystick,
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
    out.x = f.viewX + f.viewW / 2 + (x - this.camera.x) * f.scale;
    out.y = f.viewY + f.viewH / 2 + (y - this.camera.y) * f.scale;
    return out;
  }

  screenToWorld(x: number, y: number, out: ScreenPoint): ScreenPoint {
    const f = this.fit;
    out.x = this.camera.x + (x - f.viewX - f.viewW / 2) / f.scale;
    out.y = this.camera.y + (y - f.viewY - f.viewH / 2) / f.scale;
    return out;
  }

  private readonly scratch = { x: 0, y: 0 };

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
    world.scale.set(f.scale);
    world.position.set(
      f.viewX + f.viewW / 2 - this.camera.x * f.scale,
      f.viewY + f.viewH / 2 - this.camera.y * f.scale,
    );
    // Cull floor chunks outside the fixed view.
    const left = this.camera.x - VIEW_WIDTH / 2;
    const top = this.camera.y - VIEW_HEIGHT / 2;
    for (const s of this.floorSprites) {
      s.visible =
        s.x < left + VIEW_WIDTH &&
        s.x + s.width > left &&
        s.y < top + VIEW_HEIGHT &&
        s.y + s.height > top;
    }
  }
}
