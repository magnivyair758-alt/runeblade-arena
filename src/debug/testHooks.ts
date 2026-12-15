/**
 * Test hooks for Playwright and the screenshot script: read state, freeze time, step exact frames
 * and script inputs. Exposed as window.__runeblade in dev, debug and preview builds only.
 */

import { EMBER_FORGE_RUN } from '../content/gauntlet';
import { createInputFrame, type InputFrame } from '../core/inputFrame';
import type { WebGLRenderer } from 'pixi.js';
import { ActorKind } from '../sim/actors';
import { SimEventType } from '../sim/events';
import type { DebugContext } from './context';

export interface TestState {
  tick: number;
  fighter: { x: number; y: number; vx: number; vy: number; aim: number } | null;
  device: string;
  renderer: string;
  fps: number;
  camera: { x: number; y: number };
  view: { x: number; y: number; w: number; h: number; scale: number };
  contextLosses: number;
  paused: boolean;
  dummies: { x: number; y: number; hp: number; maxHp: number }[];
  hitStop: number;
  particles: number;
  /** Hit events seen since the page loaded. */
  hits: number;
  /** Spell casts that took effect, and reaction ids seen, since the page loaded. */
  casts: number;
  reactions: number[];
  projectiles: number;
  ultimate: number;
  loadout: string;
  audioReady: boolean;
  musicReady: boolean;
  /** Gauntlet: run phase, room, wave, enemies alive, kills; Battleground: phase, round, wins. */
  run: { phase: number; room: number; wave: number; enemies: number; kills: number };
  versus: { phase: number; round: number; wins: number[] };
  fighters: number;
}

export interface TestHooks {
  readonly version: string;
  state(): TestState;
  /** Stops the real-time loop; time then moves only through advance(). */
  pause(): void;
  resume(): void;
  /** Advances a paused game by `ms` in frames of `frameMs`, simulating and rendering each. */
  advance(ms: number, frameMs?: number): void;
  /** Advances a paused game by `ms` of simulation, rendering only the last frame (fast). */
  fastForward(ms: number): void;
  /** Replaces device input with a fixed frame (null gives control back to the devices). */
  setInput(frame: Partial<Omit<InputFrame, 'tick'>> | null): void;
  /** Gauntlet: removes every enemy and ends the room's waves, so the room clears. */
  skipRoom(): void;
  /** Restores the local fighter's health. */
  heal(): void;
  /** Starts a mode, as the menu does. */
  startMode(mode: 'training' | 'gauntlet' | 'battleground'): void;
  /** Picks a training loadout by index (as the loadout button does). */
  setLoadout(index: number): void;
  /** Moves the local fighter (test setup only). */
  place(x: number, y: number): void;
  /** Loses and restores the WebGL context, as a phone does under memory pressure. */
  loseContext(restoreAfterMs: number): Promise<boolean>;
}

declare global {
  interface Window {
    __runeblade?: TestHooks;
  }
}

export function installTestHooks(ctx: DebugContext): TestHooks {
  const { world, game, render, input, loop, raf, stats, audio, loadoutButton, startMode, music } =
    ctx;
  let paused = false;
  let clock = 0;
  let hits = 0;
  let casts = 0;
  const reactions: number[] = [];
  const handle = game.handleEvent.bind(game);
  game.handleEvent = (e) => {
    if (e.type === SimEventType.Hit) hits++;
    if (e.type === SimEventType.SpellEffect) casts++;
    if (e.type === SimEventType.Reaction && reactions.length < 200) reactions.push(e.amount);
    handle(e);
  };

  const hooks: TestHooks = {
    version: __APP_VERSION__,
    state() {
      const a = world.actors;
      const i = world.playerActor[0];
      const f = game.fit;
      return {
        tick: world.tick,
        fighter: i >= 0 ? { x: a.x[i], y: a.y[i], vx: a.vx[i], vy: a.vy[i], aim: a.aim[i] } : null,
        device: input.activeDevice,
        renderer: render.app.renderer.name,
        fps: stats.fps,
        camera: { x: game.camera.x, y: game.camera.y },
        view: { x: f.viewX, y: f.viewY, w: f.viewW, h: f.viewH, scale: f.scale },
        contextLosses: render.contextLosses,
        paused,
        dummies: Array.from({ length: a.highWater }, (_, k) => k)
          .filter((k) => a.alive[k] === 1 && a.kind[k] === ActorKind.Dummy)
          .map((k) => ({ x: a.x[k], y: a.y[k], hp: a.hp[k], maxHp: a.maxHp[k] })),
        hitStop: world.hitStop,
        particles: game.particleCount,
        hits,
        casts,
        reactions: [...reactions],
        projectiles: Array.from(world.projectiles.alive).filter((v) => v === 1).length,
        ultimate: world.ultimate[0],
        loadout: world.playerLoadout[0].id,
        run: {
          phase: world.run.phase,
          room: world.run.room,
          wave: world.run.wave,
          enemies: Array.from({ length: a.highWater }, (_, k) => k).filter(
            (k) => a.alive[k] === 1 && a.kind[k] === ActorKind.Enemy,
          ).length,
          kills: world.run.kills,
        },
        versus: {
          phase: world.versus.phase,
          round: world.versus.round,
          wins: Array.from(world.versus.wins),
        },
        fighters: Array.from(world.playerActor).filter((f) => f >= 0).length,
        audioReady: audio.ready,
        musicReady: music.ready,
      };
    },
    pause() {
      if (paused) return;
      paused = true;
      raf.stop();
      clock = performance.now();
      loop.reset();
      loop.advance(clock);
    },
    resume() {
      if (!paused) return;
      paused = false;
      loop.reset();
      raf.start();
    },
    advance(ms, frameMs = 1000 / 60) {
      if (!paused) this.pause();
      const end = clock + ms;
      while (clock + frameMs <= end + 1e-6) {
        clock += frameMs;
        loop.advance(clock);
      }
    },
    fastForward(ms) {
      if (!paused) this.pause();
      const step = (1000 / 60) * 5;
      const end = clock + ms;
      loop.renderEnabled = false;
      // Slow motion is a presentation effect; fast-forward runs at full speed.
      loop.timeScale = 1;
      while (clock + step <= end + 1e-6) {
        clock += step;
        loop.advance(clock);
      }
      loop.renderEnabled = true;
      clock = end;
      loop.advance(clock);
    },
    setInput(frame) {
      if (!frame) {
        input.override = null;
        return;
      }
      const f = createInputFrame();
      f.moveX = frame.moveX ?? 0;
      f.moveY = frame.moveY ?? 0;
      f.aim = frame.aim ?? 0;
      f.buttons = frame.buttons ?? 0;
      input.override = f;
    },
    startMode(mode) {
      startMode(mode);
    },
    skipRoom() {
      const a = world.actors;
      for (let i = 0; i < a.highWater; i++) if (a.kind[i] === ActorKind.Enemy) a.alive[i] = 0;
      world.run.pendingCount = 0;
      world.run.wave = EMBER_FORGE_RUN[world.run.room].waves.length;
    },
    heal() {
      const i = world.playerActor[0];
      if (i >= 0) world.actors.hp[i] = world.actors.maxHp[i];
    },
    setLoadout(index) {
      loadoutButton.select(index);
    },
    place(x, y) {
      const i = world.playerActor[0];
      if (i < 0) return;
      world.actors.x[i] = x;
      world.actors.y[i] = y;
      world.actors.vx[i] = 0;
      world.actors.vy[i] = 0;
      game.interpolation.capture(world.actors);
    },
    async loseContext(restoreAfterMs) {
      const renderer = render.app.renderer as WebGLRenderer;
      const gl = (renderer as Partial<WebGLRenderer>).gl;
      const ext = gl?.getExtension('WEBGL_lose_context');
      if (!ext) return false;
      ext.loseContext();
      await new Promise((resolve) => setTimeout(resolve, restoreAfterMs));
      ext.restoreContext();
      await new Promise((resolve) => setTimeout(resolve, 300));
      return true;
    },
  };
  window.__runeblade = hooks;
  return hooks;
}
