/**
 * Spell icons (SPEC §7.6): round badges with an element-coloured rim and an original symbol for
 * each spell, baked into one atlas for the spell bar and the touch buttons.
 */

import { Rectangle, Texture } from 'pixi.js';
import { ELEMENT_COLORS } from '../../config/colors';
import { SpellId } from '../../content/spells';
import { bakeTexture, createBakeCanvas, rgba } from './canvas';

const ICON = 96;
const ICON_ORDER = [
  SpellId.Fireball,
  SpellId.IceShards,
  SpellId.FrostNova,
  SpellId.ChainLightning,
  SpellId.Blink,
  SpellId.TidalWave,
  SpellId.ManaBurst,
  SpellId.BladeTempest,
] as const;

function badge(ctx: CanvasRenderingContext2D, cx: number, cy: number, ring: number): void {
  const r = 45;
  const fill = ctx.createRadialGradient(cx - r * 0.3, cy - r * 0.35, 2, cx, cy, r);
  fill.addColorStop(0, 'rgba(52,40,78,0.85)');
  fill.addColorStop(1, 'rgba(12,10,22,0.82)');
  ctx.fillStyle = fill;
  ctx.beginPath();
  ctx.arc(cx, cy, r, 0, Math.PI * 2);
  ctx.fill();
  ctx.lineWidth = 2.5;
  ctx.strokeStyle = rgba(ring, 0.95);
  ctx.stroke();
  ctx.lineWidth = 1;
  ctx.strokeStyle = rgba(ring, 0.3);
  ctx.beginPath();
  ctx.arc(cx, cy, r - 6, 0, Math.PI * 2);
  ctx.stroke();
}

export function glow(ctx: CanvasRenderingContext2D, color: number, blur: number): void {
  ctx.shadowColor = rgba(color, 0.95);
  ctx.shadowBlur = blur;
}

function crystal(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  len: number,
  w: number,
  angle: number,
): void {
  ctx.save();
  ctx.translate(x, y);
  ctx.rotate(angle);
  ctx.beginPath();
  ctx.moveTo(0, -len / 2);
  ctx.lineTo(w / 2, -len / 8);
  ctx.lineTo(0, len / 2);
  ctx.lineTo(-w / 2, -len / 8);
  ctx.closePath();
  ctx.fill();
  ctx.restore();
}

const DRAW: Readonly<Record<number, (ctx: CanvasRenderingContext2D) => void>> = {
  [SpellId.Fireball]: (ctx) => {
    const c = ELEMENT_COLORS.fire;
    glow(ctx, c.core, 10);
    const g = ctx.createRadialGradient(48, 56, 2, 48, 52, 26);
    g.addColorStop(0, '#fff7d6');
    g.addColorStop(0.4, rgba(c.glow));
    g.addColorStop(1, rgba(c.core));
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.moveTo(48, 20);
    ctx.bezierCurveTo(64, 36, 72, 50, 68, 62);
    ctx.bezierCurveTo(64, 76, 32, 76, 28, 62);
    ctx.bezierCurveTo(24, 50, 34, 40, 40, 30);
    ctx.bezierCurveTo(42, 40, 46, 42, 48, 20);
    ctx.fill();
  },
  [SpellId.IceShards]: (ctx) => {
    glow(ctx, ELEMENT_COLORS.frost.core, 8);
    ctx.fillStyle = '#eafcff';
    crystal(ctx, 34, 52, 40, 12, -0.45);
    crystal(ctx, 48, 46, 46, 13, 0);
    crystal(ctx, 62, 52, 40, 12, 0.45);
  },
  [SpellId.FrostNova]: (ctx) => {
    glow(ctx, ELEMENT_COLORS.frost.core, 8);
    ctx.strokeStyle = '#eafcff';
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.arc(48, 48, 13, 0, Math.PI * 2);
    ctx.stroke();
    ctx.fillStyle = '#eafcff';
    for (let k = 0; k < 8; k++) {
      const a = (k / 8) * Math.PI * 2;
      crystal(ctx, 48 + Math.cos(a) * 26, 48 + Math.sin(a) * 26, 16, 6, a + Math.PI / 2);
    }
  },
  [SpellId.ChainLightning]: (ctx) => {
    glow(ctx, ELEMENT_COLORS.storm.core, 10);
    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 4;
    ctx.lineJoin = 'round';
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(30, 22);
    ctx.lineTo(50, 42);
    ctx.lineTo(38, 50);
    ctx.lineTo(62, 74);
    ctx.stroke();
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    ctx.moveTo(50, 42);
    ctx.lineTo(66, 34);
    ctx.lineTo(72, 40);
    ctx.stroke();
  },
  [SpellId.Blink]: (ctx) => {
    glow(ctx, ELEMENT_COLORS.storm.core, 10);
    ctx.fillStyle = '#ffffff';
    for (let k = 0; k < 5; k++) {
      ctx.globalAlpha = 0.25 + k * 0.15;
      ctx.beginPath();
      ctx.arc(24 + k * 9, 62 - k * 5 - (k * k) / 2, 2.5 + k * 0.6, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.globalAlpha = 1;
    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.arc(66, 34, 9, 0, Math.PI * 2);
    ctx.stroke();
  },
  [SpellId.TidalWave]: (ctx) => {
    const c = ELEMENT_COLORS.tide;
    glow(ctx, c.core, 8);
    ctx.fillStyle = rgba(c.glow);
    ctx.beginPath();
    ctx.moveTo(20, 68);
    ctx.bezierCurveTo(24, 40, 52, 22, 70, 34);
    ctx.bezierCurveTo(58, 32, 50, 42, 56, 50);
    ctx.bezierCurveTo(62, 56, 72, 52, 76, 46);
    ctx.bezierCurveTo(78, 62, 64, 72, 50, 70);
    ctx.lineTo(20, 70);
    ctx.closePath();
    ctx.fill();
  },
  [SpellId.ManaBurst]: (ctx) => {
    glow(ctx, ELEMENT_COLORS.arcane.core, 10);
    ctx.strokeStyle = rgba(ELEMENT_COLORS.arcane.glow);
    ctx.lineWidth = 3;
    for (const r of [8, 18, 27]) {
      ctx.beginPath();
      ctx.arc(48, 48, r, 0, Math.PI * 2);
      ctx.stroke();
    }
  },
  [SpellId.BladeTempest]: (ctx) => {
    glow(ctx, ELEMENT_COLORS.physical.glow, 8);
    ctx.fillStyle = '#fff3da';
    for (let k = 0; k < 5; k++) {
      ctx.save();
      ctx.translate(48, 48);
      ctx.rotate((k / 5) * Math.PI * 2);
      ctx.beginPath();
      ctx.moveTo(6, -24);
      ctx.lineTo(12, -10);
      ctx.lineTo(4, -8);
      ctx.closePath();
      ctx.fill();
      ctx.restore();
    }
    ctx.beginPath();
    ctx.arc(48, 48, 5, 0, Math.PI * 2);
    ctx.fill();
  },
};

const ICON_RING: Readonly<Record<number, number>> = {
  [SpellId.Fireball]: ELEMENT_COLORS.fire.core,
  [SpellId.IceShards]: ELEMENT_COLORS.frost.core,
  [SpellId.FrostNova]: ELEMENT_COLORS.frost.core,
  [SpellId.ChainLightning]: ELEMENT_COLORS.storm.core,
  [SpellId.Blink]: ELEMENT_COLORS.storm.core,
  [SpellId.TidalWave]: ELEMENT_COLORS.tide.core,
  [SpellId.ManaBurst]: ELEMENT_COLORS.arcane.core,
  [SpellId.BladeTempest]: 0xe9c46a,
};

export function spellIcons(): Record<number, Texture> {
  const b = createBakeCanvas(ICON * 4, ICON * 2, 2);
  const { ctx } = b;
  ICON_ORDER.forEach((id, k) => {
    const ox = (k % 4) * ICON;
    const oy = Math.floor(k / 4) * ICON;
    ctx.save();
    ctx.translate(ox, oy);
    badge(ctx, 48, 48, ICON_RING[id]);
    DRAW[id](ctx);
    ctx.restore();
  });
  const atlas = bakeTexture(b, 'spellIcons');
  const out: Record<number, Texture> = {};
  ICON_ORDER.forEach((id, k) => {
    out[id] = new Texture({
      source: atlas.source,
      frame: new Rectangle((k % 4) * ICON, Math.floor(k / 4) * ICON, ICON, ICON),
    });
  });
  return out;
}
