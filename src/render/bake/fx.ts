/**
 * Baked effect art (SPEC §8): a particle atlas (one texture source, so every particle batches in
 * one draw call), the sword smear, a shockwave ring, damage-number digits and touch button icons.
 */

import { Rectangle, Texture } from 'pixi.js';
import { bakeTexture, createBakeCanvas, radialFill, type BakeCanvas } from './canvas';

export type ParticleFrame =
  'dot' | 'spark' | 'star' | 'smoke' | 'chip' | 'flame' | 'shard' | 'drop';

export interface FxAtlas {
  readonly particles: Readonly<Record<ParticleFrame, Texture>>;
  /** Crescent smear of a sword swing, centred on the swing origin, pointing along +x. */
  readonly slash: Texture;
  readonly ring: Texture;
  /** Digits 0-9 for damage numbers. */
  readonly digits: readonly Texture[];
  readonly buttonAttack: Texture;
  readonly buttonDash: Texture;
  readonly buttonGuard: Texture;
}

/** Frame rectangles inside the particle atlas (logical units). */
const FRAMES: Readonly<Record<ParticleFrame, readonly [number, number, number, number]>> = {
  dot: [0, 0, 32, 32],
  star: [32, 0, 32, 32],
  smoke: [64, 0, 48, 48],
  spark: [0, 48, 64, 16],
  chip: [112, 0, 16, 16],
  flame: [0, 64, 24, 32],
  shard: [24, 64, 16, 32],
  drop: [40, 64, 16, 24],
};

function particleAtlas(): Record<ParticleFrame, Texture> {
  const b = createBakeCanvas(128, 96, 2);
  const { ctx } = b;
  radialFill(b, 16, 16, 16, [
    [0, 'rgba(255,255,255,1)'],
    [0.3, 'rgba(255,255,255,0.6)'],
    [1, 'rgba(255,255,255,0)'],
  ]);
  // Four-point glint.
  ctx.save();
  ctx.translate(48, 16);
  const glow = ctx.createRadialGradient(0, 0, 0, 0, 0, 16);
  glow.addColorStop(0, 'rgba(255,255,255,0.9)');
  glow.addColorStop(0.25, 'rgba(255,255,255,0.25)');
  glow.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = glow;
  ctx.fillRect(-16, -16, 32, 32);
  ctx.fillStyle = 'rgba(255,255,255,1)';
  for (let k = 0; k < 2; k++) {
    ctx.beginPath();
    ctx.moveTo(-15, 0);
    ctx.lineTo(0, -1.6);
    ctx.lineTo(15, 0);
    ctx.lineTo(0, 1.6);
    ctx.closePath();
    ctx.fill();
    ctx.rotate(Math.PI / 2);
  }
  ctx.restore();
  // Smoke puff (normal blend, tinted at runtime).
  radialFill(b, 88, 24, 24, [
    [0, 'rgba(255,255,255,0.55)'],
    [0.5, 'rgba(255,255,255,0.28)'],
    [1, 'rgba(255,255,255,0)'],
  ]);
  // Spark streak: bright head, fading tail, along +x.
  const streak = ctx.createLinearGradient(0, 56, 64, 56);
  streak.addColorStop(0, 'rgba(255,255,255,0)');
  streak.addColorStop(0.7, 'rgba(255,255,255,0.7)');
  streak.addColorStop(1, 'rgba(255,255,255,1)');
  ctx.fillStyle = streak;
  ctx.beginPath();
  ctx.moveTo(0, 56);
  ctx.quadraticCurveTo(40, 51, 64, 56);
  ctx.quadraticCurveTo(40, 61, 0, 56);
  ctx.fill();
  // Debris chip.
  ctx.fillStyle = 'rgba(255,255,255,1)';
  ctx.beginPath();
  ctx.moveTo(113, 6);
  ctx.lineTo(121, 1);
  ctx.lineTo(127, 9);
  ctx.lineTo(118, 15);
  ctx.closePath();
  ctx.fill();

  // Flame tongue: soft teardrop, bright at the base, pointing up (-y).
  const flame = ctx.createRadialGradient(12, 86, 1, 12, 82, 14);
  flame.addColorStop(0, 'rgba(255,255,255,1)');
  flame.addColorStop(0.45, 'rgba(255,255,255,0.55)');
  flame.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = flame;
  ctx.beginPath();
  ctx.moveTo(12, 65);
  ctx.bezierCurveTo(20, 76, 23, 84, 21, 89);
  ctx.bezierCurveTo(19, 95, 5, 95, 3, 89);
  ctx.bezierCurveTo(1, 84, 4, 76, 12, 65);
  ctx.fill();
  // Ice shard: a hard-edged crystal with a bright facet.
  ctx.fillStyle = 'rgba(255,255,255,0.75)';
  ctx.beginPath();
  ctx.moveTo(32, 65);
  ctx.lineTo(38, 78);
  ctx.lineTo(32, 95);
  ctx.lineTo(26, 78);
  ctx.closePath();
  ctx.fill();
  ctx.fillStyle = 'rgba(255,255,255,1)';
  ctx.beginPath();
  ctx.moveTo(32, 65);
  ctx.lineTo(35, 78);
  ctx.lineTo(32, 95);
  ctx.closePath();
  ctx.fill();
  // Water droplet.
  const drop = ctx.createRadialGradient(47, 81, 1, 48, 80, 7);
  drop.addColorStop(0, 'rgba(255,255,255,1)');
  drop.addColorStop(1, 'rgba(255,255,255,0.35)');
  ctx.fillStyle = drop;
  ctx.beginPath();
  ctx.moveTo(48, 66);
  ctx.bezierCurveTo(52, 74, 55, 78, 54, 82);
  ctx.bezierCurveTo(53, 88, 43, 88, 42, 82);
  ctx.bezierCurveTo(41, 78, 44, 74, 48, 66);
  ctx.fill();

  const atlas = bakeTexture(b, 'particles');
  const out = {} as Record<ParticleFrame, Texture>;
  for (const name of Object.keys(FRAMES) as ParticleFrame[]) {
    const [x, y, w, h] = FRAMES[name];
    // Frames are in the source's logical units (pixels divided by its resolution).
    out[name] = new Texture({ source: atlas.source, frame: new Rectangle(x, y, w, h) });
  }
  return out;
}

function slash(): Texture {
  // A 140-degree crescent of radius 100 with a bright leading edge, centred at (110, 110).
  const b = createBakeCanvas(220, 220, 2);
  const { ctx } = b;
  const c = 110;
  const sweep = (140 * Math.PI) / 180;
  const steps = 48;
  for (let s = 0; s < steps; s++) {
    const t0 = s / steps;
    const t1 = (s + 1) / steps;
    const a0 = -sweep / 2 + sweep * t0;
    const a1 = -sweep / 2 + sweep * t1;
    // Thick and bright toward the leading edge (t = 1), thin and faint at the tail.
    const thick = 4 + 30 * Math.pow(t1, 1.6);
    const alpha = 0.05 + 0.95 * Math.pow(t1, 2.2);
    ctx.beginPath();
    ctx.arc(c, c, 100, a0, a1);
    ctx.arc(c, c, 100 - thick, a1, a0, true);
    ctx.closePath();
    const g = ctx.createRadialGradient(c, c, 100 - thick, c, c, 100);
    g.addColorStop(0, `rgba(255,236,200,${alpha * 0.25})`);
    g.addColorStop(1, `rgba(255,255,255,${alpha})`);
    ctx.fillStyle = g;
    ctx.fill();
  }
  return bakeTexture(b, 'slash');
}

function ring(): Texture {
  const b = createBakeCanvas(128, 128, 2);
  const { ctx } = b;
  const g = ctx.createRadialGradient(64, 64, 40, 64, 64, 62);
  g.addColorStop(0, 'rgba(255,255,255,0)');
  g.addColorStop(0.75, 'rgba(255,255,255,0.85)');
  g.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.arc(64, 64, 62, 0, Math.PI * 2);
  ctx.fill();
  return bakeTexture(b, 'ring');
}

function digits(): Texture[] {
  const w = 22;
  const h = 32;
  const b = createBakeCanvas(w * 10, h, 3);
  const { ctx } = b;
  ctx.font = '800 28px system-ui, "Segoe UI", Roboto, Arial, sans-serif';
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  ctx.lineJoin = 'round';
  for (let d = 0; d < 10; d++) {
    const x = d * w + w / 2;
    ctx.lineWidth = 5;
    ctx.strokeStyle = 'rgba(20,10,4,0.9)';
    ctx.strokeText(String(d), x, h / 2 + 1);
    ctx.fillStyle = '#ffffff';
    ctx.fillText(String(d), x, h / 2 + 1);
  }
  const atlas = bakeTexture(b, 'digits');
  return Array.from(
    { length: 10 },
    (_, d) => new Texture({ source: atlas.source, frame: new Rectangle(d * w, 0, w, h) }),
  );
}

function buttonBase(b: BakeCanvas, r: number): void {
  const { ctx } = b;
  const c = b.width / 2;
  const fill = ctx.createRadialGradient(c - r * 0.3, c - r * 0.35, 2, c, c, r);
  fill.addColorStop(0, 'rgba(60,46,86,0.75)');
  fill.addColorStop(1, 'rgba(14,11,24,0.7)');
  ctx.fillStyle = fill;
  ctx.beginPath();
  ctx.arc(c, c, r, 0, Math.PI * 2);
  ctx.fill();
  ctx.lineWidth = 2.5;
  ctx.strokeStyle = 'rgba(240,206,130,0.9)';
  ctx.stroke();
  ctx.lineWidth = 1;
  ctx.strokeStyle = 'rgba(240,206,130,0.3)';
  ctx.beginPath();
  ctx.arc(c, c, r - 6, 0, Math.PI * 2);
  ctx.stroke();
}

/** Attack button: a rune sword, 96 CSS px. */
function buttonAttack(): Texture {
  const b = createBakeCanvas(96, 96, 3);
  buttonBase(b, 45);
  const { ctx } = b;
  ctx.save();
  ctx.translate(48, 48);
  ctx.rotate(-Math.PI / 4);
  ctx.shadowColor = 'rgba(255,214,140,0.9)';
  ctx.shadowBlur = 8;
  ctx.fillStyle = '#fff3da';
  ctx.beginPath();
  ctx.moveTo(0, -30);
  ctx.lineTo(5, -22);
  ctx.lineTo(4, 8);
  ctx.lineTo(-4, 8);
  ctx.lineTo(-5, -22);
  ctx.closePath();
  ctx.fill();
  ctx.fillStyle = '#e9c46a';
  ctx.fillRect(-13, 8, 26, 4);
  ctx.fillRect(-2.5, 12, 5, 13);
  ctx.beginPath();
  ctx.arc(0, 28, 3.5, 0, Math.PI * 2);
  ctx.fill();
  ctx.restore();
  return bakeTexture(b, 'buttonAttack');
}

/** Dash button: double chevron, 72 CSS px. */
function buttonDash(): Texture {
  const b = createBakeCanvas(72, 72, 3);
  buttonBase(b, 33);
  const { ctx } = b;
  ctx.shadowColor = 'rgba(255,214,140,0.9)';
  ctx.shadowBlur = 6;
  ctx.strokeStyle = '#fff3da';
  ctx.lineWidth = 4.5;
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  for (const dx of [-7, 6]) {
    ctx.beginPath();
    ctx.moveTo(29 + dx, 24);
    ctx.lineTo(39 + dx, 36);
    ctx.lineTo(29 + dx, 48);
    ctx.stroke();
  }
  return bakeTexture(b, 'buttonDash');
}

/** Guard button: a rounded kite shield with a centre ridge, 72 CSS px. */
function buttonGuard(): Texture {
  const b = createBakeCanvas(72, 72, 3);
  buttonBase(b, 33);
  const { ctx } = b;
  ctx.shadowColor = 'rgba(160,220,255,0.9)';
  ctx.shadowBlur = 6;
  ctx.strokeStyle = '#e6f6ff';
  ctx.lineWidth = 4;
  ctx.lineJoin = 'round';
  ctx.beginPath();
  ctx.moveTo(36, 20);
  ctx.quadraticCurveTo(46, 24, 50, 24);
  ctx.quadraticCurveTo(50, 44, 36, 53);
  ctx.quadraticCurveTo(22, 44, 22, 24);
  ctx.quadraticCurveTo(26, 24, 36, 20);
  ctx.closePath();
  ctx.stroke();
  ctx.lineWidth = 2.5;
  ctx.beginPath();
  ctx.moveTo(36, 26);
  ctx.lineTo(36, 46);
  ctx.stroke();
  return bakeTexture(b, 'buttonGuard');
}

export function bakeFx(): FxAtlas {
  return {
    particles: particleAtlas(),
    slash: slash(),
    ring: ring(),
    digits: digits(),
    buttonAttack: buttonAttack(),
    buttonDash: buttonDash(),
    buttonGuard: buttonGuard(),
  };
}
