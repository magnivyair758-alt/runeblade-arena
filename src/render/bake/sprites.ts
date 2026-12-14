/**
 * Baked sprite art for Phase 0: the glowing placeholder fighter, soft glows, the vignette and the
 * touch joystick. Everything is drawn in code (SPEC §2.6); white parts are tinted at runtime.
 */

import type { Texture } from 'pixi.js';
import { Rng } from '../../core/rng';
import { bakeTexture, createBakeCanvas, radialFill } from './canvas';
import { drawGlyph, makeGlyph } from './runes';

export interface SpriteAtlas {
  /** Soft white dot, 64 units: motes, trails, light pools (tinted). */
  readonly softDot: Texture;
  /** Fighter body orb, 64 units, radius 22 core. */
  readonly orb: Texture;
  /** Additive halo around the fighter, 192 units. */
  readonly halo: Texture;
  /** Floating aim blade, 56 x 20 units, pointing along +x. */
  readonly blade: Texture;
  /** Soft contact shadow ellipse, 76 x 34 units. */
  readonly shadow: Texture;
  /** White rune ring, 112 units; shown squashed for the 3/4 view and tinted with the team colour. */
  readonly ring: Texture;
  /** Screen vignette, stretched over the view. */
  readonly vignette: Texture;
  /** Touch joystick base and knob, in CSS px. */
  readonly stickBase: Texture;
  readonly stickKnob: Texture;
}

/** Pixels per unit for world sprites: sharp up to 2x world scale, mipmapped below. */
const WORLD_SCALE = 2;

function softDot(): Texture {
  const b = createBakeCanvas(64, 64, WORLD_SCALE);
  radialFill(b, 32, 32, 32, [
    [0, 'rgba(255,255,255,1)'],
    [0.22, 'rgba(255,255,255,0.55)'],
    [0.55, 'rgba(255,255,255,0.12)'],
    [1, 'rgba(255,255,255,0)'],
  ]);
  return bakeTexture(b, 'softDot');
}

function orb(): Texture {
  const b = createBakeCanvas(64, 64, WORLD_SCALE);
  const { ctx } = b;
  const cx = 32;
  const cy = 32;
  // Body: lit from the upper left, as in the 3/4 view.
  const body = ctx.createRadialGradient(cx - 7, cy - 8, 1, cx, cy, 24);
  body.addColorStop(0, '#fffaf0');
  body.addColorStop(0.3, '#ffe8b8');
  body.addColorStop(0.66, '#e8ad52');
  body.addColorStop(1, '#6b3d16');
  ctx.fillStyle = body;
  ctx.beginPath();
  ctx.arc(cx, cy, 22, 0, Math.PI * 2);
  ctx.fill();
  // Etched core rune.
  ctx.strokeStyle = 'rgba(92,48,12,0.55)';
  ctx.lineWidth = 1.6;
  ctx.lineCap = 'round';
  drawGlyph(ctx, makeGlyph(new Rng(0x0b5)), cx + 1, cy + 2, 17);
  // Rim light and a crisp edge.
  ctx.lineWidth = 1.4;
  ctx.strokeStyle = 'rgba(255,238,196,0.95)';
  ctx.beginPath();
  ctx.arc(cx, cy, 21.4, Math.PI * 0.95, Math.PI * 1.85);
  ctx.stroke();
  ctx.strokeStyle = 'rgba(70,36,10,0.9)';
  ctx.lineWidth = 1.2;
  ctx.beginPath();
  ctx.arc(cx, cy, 22, 0, Math.PI * 2);
  ctx.stroke();
  // Specular glint.
  ctx.fillStyle = 'rgba(255,255,255,0.85)';
  ctx.beginPath();
  ctx.ellipse(cx - 8, cy - 10, 5, 2.8, -0.5, 0, Math.PI * 2);
  ctx.fill();
  return bakeTexture(b, 'orb');
}

function halo(): Texture {
  const b = createBakeCanvas(192, 192, 1);
  radialFill(b, 96, 96, 96, [
    [0, 'rgba(255,226,160,0.75)'],
    [0.18, 'rgba(255,206,128,0.34)'],
    [0.45, 'rgba(255,172,84,0.09)'],
    [1, 'rgba(255,150,60,0)'],
  ]);
  return bakeTexture(b, 'halo');
}

function blade(): Texture {
  const b = createBakeCanvas(56, 20, WORLD_SCALE * 2);
  const { ctx } = b;
  ctx.shadowColor = 'rgba(255,214,140,0.9)';
  ctx.shadowBlur = 6 * WORLD_SCALE * 2;
  const g = ctx.createLinearGradient(2, 10, 52, 10);
  g.addColorStop(0, 'rgba(255,226,170,0.25)');
  g.addColorStop(0.45, 'rgba(255,240,205,0.85)');
  g.addColorStop(1, 'rgba(255,255,255,1)');
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.moveTo(2, 10);
  ctx.lineTo(16, 5);
  ctx.lineTo(52, 10);
  ctx.lineTo(16, 15);
  ctx.closePath();
  ctx.fill();
  ctx.shadowBlur = 0;
  ctx.strokeStyle = 'rgba(255,255,255,0.9)';
  ctx.lineWidth = 0.8;
  ctx.beginPath();
  ctx.moveTo(14, 10);
  ctx.lineTo(50, 10);
  ctx.stroke();
  return bakeTexture(b, 'blade');
}

function shadow(): Texture {
  const b = createBakeCanvas(76, 34, WORLD_SCALE);
  const { ctx } = b;
  ctx.save();
  ctx.translate(38, 17);
  ctx.scale(1, 34 / 76);
  const g = ctx.createRadialGradient(0, 0, 0, 0, 0, 38);
  g.addColorStop(0, 'rgba(0,0,0,0.7)');
  g.addColorStop(0.55, 'rgba(0,0,0,0.38)');
  g.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.arc(0, 0, 38, 0, Math.PI * 2);
  ctx.fill();
  ctx.restore();
  return bakeTexture(b, 'shadow');
}

function ring(): Texture {
  const b = createBakeCanvas(112, 112, WORLD_SCALE);
  const { ctx } = b;
  const c = 56;
  ctx.strokeStyle = 'rgba(255,255,255,0.95)';
  ctx.shadowColor = 'rgba(255,255,255,0.8)';
  ctx.shadowBlur = 4 * WORLD_SCALE;
  ctx.lineWidth = 2.2;
  ctx.beginPath();
  ctx.arc(c, c, 40, 0, Math.PI * 2);
  ctx.stroke();
  ctx.lineWidth = 1;
  ctx.globalAlpha = 0.6;
  ctx.beginPath();
  ctx.arc(c, c, 46, 0, Math.PI * 2);
  ctx.stroke();
  // Rune notches between the rings: they reveal the ring's slow spin.
  ctx.globalAlpha = 0.95;
  ctx.lineWidth = 1.6;
  ctx.lineCap = 'round';
  for (let i = 0; i < 6; i++) {
    const a = (i / 6) * Math.PI * 2;
    ctx.beginPath();
    ctx.arc(c, c, 43, a, a + 0.32);
    ctx.stroke();
  }
  return bakeTexture(b, 'ring');
}

function vignette(): Texture {
  const b = createBakeCanvas(256, 256, 1);
  const { ctx } = b;
  const g = ctx.createRadialGradient(128, 128, 60, 128, 128, 182);
  g.addColorStop(0, 'rgba(4,3,10,0)');
  g.addColorStop(0.6, 'rgba(4,3,10,0.22)');
  g.addColorStop(1, 'rgba(4,3,10,0.72)');
  ctx.fillStyle = g;
  ctx.fillRect(0, 0, 256, 256);
  return bakeTexture(b, 'vignette', false);
}

function stickBase(): Texture {
  const b = createBakeCanvas(160, 160, 2);
  const { ctx } = b;
  radialFill(b, 80, 80, 70, [
    [0, 'rgba(18,14,30,0.10)'],
    [0.85, 'rgba(18,14,30,0.42)'],
    [1, 'rgba(18,14,30,0)'],
  ]);
  ctx.strokeStyle = 'rgba(255,232,182,0.8)';
  ctx.lineWidth = 2.5;
  ctx.beginPath();
  ctx.arc(80, 80, 64, 0, Math.PI * 2);
  ctx.stroke();
  ctx.lineWidth = 2;
  ctx.lineCap = 'round';
  for (let i = 0; i < 8; i++) {
    const a = (i / 8) * Math.PI * 2;
    ctx.beginPath();
    ctx.moveTo(80 + Math.cos(a) * 56, 80 + Math.sin(a) * 56);
    ctx.lineTo(80 + Math.cos(a) * 60, 80 + Math.sin(a) * 60);
    ctx.stroke();
  }
  return bakeTexture(b, 'stickBase');
}

function stickKnob(): Texture {
  const b = createBakeCanvas(80, 80, 2);
  const { ctx } = b;
  radialFill(b, 40, 40, 40, [
    [0, 'rgba(255,214,140,0.45)'],
    [1, 'rgba(255,190,100,0)'],
  ]);
  const g = ctx.createRadialGradient(34, 33, 2, 40, 40, 26);
  g.addColorStop(0, 'rgba(255,250,235,0.98)');
  g.addColorStop(0.6, 'rgba(240,196,120,0.92)');
  g.addColorStop(1, 'rgba(150,96,40,0.9)');
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.arc(40, 40, 26, 0, Math.PI * 2);
  ctx.fill();
  ctx.strokeStyle = 'rgba(255,240,210,0.9)';
  ctx.lineWidth = 1.5;
  ctx.stroke();
  return bakeTexture(b, 'stickKnob');
}

/** Bakes every Phase 0 sprite. */
export function bakeSprites(): SpriteAtlas {
  return {
    softDot: softDot(),
    orb: orb(),
    halo: halo(),
    blade: blade(),
    shadow: shadow(),
    ring: ring(),
    vignette: vignette(),
    stickBase: stickBase(),
    stickKnob: stickKnob(),
  };
}
