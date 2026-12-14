/**
 * Debug overlay: frame timing, simulation and input state. Developer-facing, English only, and
 * stripped from production builds. F3 or a tap on it toggles between one line and the full view.
 */

import { VIEW_WIDTH } from '../config/constants';
import type { DebugContext } from './context';

const REFRESH_MS = 250;

function bits(value: number): string {
  return value.toString(2).padStart(9, '0');
}

function fmt(value: number, digits = 1): string {
  return value.toFixed(digits);
}

export class DebugOverlay {
  private readonly el = document.createElement('pre');
  private readonly ctx: DebugContext;
  private expanded = true;
  private timer = 0;

  constructor(ctx: DebugContext) {
    this.ctx = ctx;
    const el = this.el;
    el.dataset.uiControl = '';
    el.dataset.testid = 'debug-overlay';
    el.setAttribute('dir', 'ltr');
    el.lang = 'en';
    Object.assign(el.style, {
      position: 'absolute',
      left: 'calc(env(safe-area-inset-left, 0px) + 8px)',
      top: 'calc(env(safe-area-inset-top, 0px) + 8px)',
      margin: '0',
      padding: '6px 9px',
      maxWidth: 'calc(100vw - 140px)',
      overflow: 'hidden',
      font: '11px/1.35 ui-monospace, SFMono-Regular, Menlo, Consolas, monospace',
      color: '#d9f7c7',
      background: 'rgba(4, 8, 6, 0.72)',
      border: '1px solid rgba(160, 255, 140, 0.25)',
      borderRadius: '6px',
      pointerEvents: 'auto',
      whiteSpace: 'pre',
      cursor: 'pointer',
      zIndex: '5',
    });
    el.addEventListener('pointerdown', (e) => {
      e.stopPropagation();
      this.toggle();
    });
    window.addEventListener('keydown', (e) => {
      if (e.code === 'F3') {
        e.preventDefault();
        this.toggle();
      }
    });
    document.getElementById('ui')?.append(el);
    this.timer = window.setInterval(() => {
      this.refresh();
    }, REFRESH_MS);
    this.refresh();
  }

  toggle(): void {
    this.expanded = !this.expanded;
    this.refresh();
  }

  dispose(): void {
    window.clearInterval(this.timer);
    this.el.remove();
  }

  private refresh(): void {
    const { world, game, render, input, loop, stats, frames, tier, device } = this.ctx;
    const head = `FPS ${fmt(stats.fps, 0)} · ${fmt(stats.frameMsAvg)} ms (max ${fmt(stats.frameMsMax)})`;
    if (!this.expanded) {
      this.el.textContent = head;
      return;
    }
    const f = frames[0];
    const a = world.actors;
    const i = world.playerActor[0];
    const fighter =
      i >= 0
        ? `P1 x=${fmt(a.x[i])} y=${fmt(a.y[i])} v=(${fmt(a.vx[i])}, ${fmt(a.vy[i])}) |v|=${fmt(Math.hypot(a.vx[i], a.vy[i]))}`
        : 'P1 none';
    const pad = input.gamepad.blocked ? 'blocked' : input.gamepad.activeId || 'none';
    this.el.textContent = [
      `Runeblade Arena ${__APP_VERSION__} (${__BUILD_SHA__}) · debug build`,
      `${head} · cap ${loop.maxFps || 'off'}`,
      `sim ${fmt(stats.simMsAvg, 3)} ms/tick · render ${fmt(stats.renderMsAvg, 2)} ms · ${fmt(stats.ticksPerSecond, 0)} ticks/s`,
      `tick ${world.tick} · ${render.app.renderer.name} · res ${fmt(render.resolution, 2)} · tier ${tier.id} · ${fmt(game.fit.scale * VIEW_WIDTH, 0)}px view`,
      `device ${input.activeDevice}${device.isPhone ? ' (phone)' : ''} · move ${f.moveX},${f.moveY} · aim ${f.aim} · btn ${bits(f.buttons)}`,
      fighter,
      `camera ${fmt(game.camera.x, 0)},${fmt(game.camera.y, 0)} · gamepad ${pad} · ctx lost ${render.contextLosses}`,
    ].join('\n');
  }
}
