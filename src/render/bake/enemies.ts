/**
 * Baked enemy and forge art (SPEC §6.3, §6.4, §7): ember-forged creatures drawn in code, lit from
 * the upper left, with glowing cracks and eyes in forge orange (danger red stays for telegraphs).
 * Original designs.
 */

import { Rectangle, Texture } from 'pixi.js';
import { Species } from '../../content/enemies';
import { Rng } from '../../core/rng';
import { bakeTexture, createBakeCanvas, radialFill } from './canvas';

export interface BodyArt {
  readonly texture: Texture;
  /** Anchor at the feet, as a fraction of the texture. */
  readonly anchorX: number;
  readonly anchorY: number;
  /** Height of the eyes/centre above the feet, for effects. */
  readonly chest: number;
}

export interface EnemyArt {
  readonly bodies: Readonly<Record<number, BodyArt>>;
  readonly shield: Texture;
  readonly barrel: Texture;
  readonly brazier: Texture;
  readonly lava: Texture;
  readonly meteor: Texture;
  /** Glowing furnace in the Cinderhulk's chest (tinted and pulsed at runtime). */
  readonly furnace: Texture;
}

type Ctx = CanvasRenderingContext2D;

function ember(ctx: Ctx, x: number, y: number, r: number, alpha = 1): void {
  const g = ctx.createRadialGradient(x, y, 0, x, y, r);
  g.addColorStop(0, `rgba(255,240,200,${alpha})`);
  g.addColorStop(0.35, `rgba(255,170,70,${alpha})`);
  g.addColorStop(1, 'rgba(255,90,20,0)');
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.arc(x, y, r, 0, Math.PI * 2);
  ctx.fill();
}

/** Glowing cracks wandering over a region. */
function cracks(
  ctx: Ctx,
  rng: Rng,
  x: number,
  y: number,
  w: number,
  h: number,
  count: number,
): void {
  ctx.lineCap = 'round';
  for (let k = 0; k < count; k++) {
    let px = x + rng.float() * w;
    let py = y + rng.float() * h;
    ctx.beginPath();
    ctx.moveTo(px, py);
    for (let s = 0; s < 3; s++) {
      px += (rng.float() - 0.5) * w * 0.35;
      py += (rng.float() - 0.3) * h * 0.3;
      ctx.lineTo(px, py);
    }
    ctx.strokeStyle = 'rgba(255,140,50,0.35)';
    ctx.lineWidth = 3.2;
    ctx.stroke();
    ctx.strokeStyle = 'rgba(255,214,140,0.9)';
    ctx.lineWidth = 1.2;
    ctx.stroke();
  }
}

/** A rounded rock-like blob filled with a top-left lit gradient. */
function rock(
  ctx: Ctx,
  cx: number,
  cy: number,
  rx: number,
  ry: number,
  light: string,
  dark: string,
): void {
  const g = ctx.createLinearGradient(cx - rx, cy - ry, cx + rx, cy + ry);
  g.addColorStop(0, light);
  g.addColorStop(1, dark);
  ctx.fillStyle = g;
  ctx.beginPath();
  ctx.ellipse(cx, cy, rx, ry, 0, 0, Math.PI * 2);
  ctx.fill();
}

function husk(ctx: Ctx, rng: Rng): void {
  // Hunched ash-golem: heavy shoulders, long arms, a small head sunk forward.
  rock(ctx, 22, 62, 10, 22, '#3b3433', '#151112');
  rock(ctx, 62, 62, 10, 22, '#3b3433', '#151112');
  rock(ctx, 42, 54, 24, 26, '#4a403d', '#171213');
  rock(ctx, 42, 36, 14, 12, '#544945', '#1d1717');
  rock(ctx, 32, 86, 8, 6, '#2d2726', '#0f0c0c');
  rock(ctx, 52, 86, 8, 6, '#2d2726', '#0f0c0c');
  cracks(ctx, rng, 24, 40, 36, 34, 4);
  ember(ctx, 37, 35, 3.6);
  ember(ctx, 47, 35, 3.6);
}

function slinger(ctx: Ctx, rng: Rng): void {
  // Lean hooded skirmisher with a sling loop at its side.
  ctx.fillStyle = '#2a1b17';
  ctx.beginPath();
  ctx.moveTo(35, 18);
  ctx.quadraticCurveTo(56, 32, 50, 86);
  ctx.lineTo(20, 86);
  ctx.quadraticCurveTo(14, 32, 35, 18);
  ctx.fill();
  rock(ctx, 35, 30, 11, 12, '#4a2f26', '#1a100d');
  ctx.fillStyle = '#0b0606';
  ctx.beginPath();
  ctx.ellipse(35, 32, 7, 6, 0, 0, Math.PI * 2);
  ctx.fill();
  ember(ctx, 32, 32, 2.6);
  ember(ctx, 38, 32, 2.6);
  ctx.strokeStyle = '#a07a4a';
  ctx.lineWidth = 1.6;
  ctx.beginPath();
  ctx.moveTo(52, 48);
  ctx.quadraticCurveTo(66, 62, 56, 72);
  ctx.stroke();
  ember(ctx, 57, 73, 4, 0.9);
  cracks(ctx, rng, 24, 46, 22, 30, 2);
}

function bulwark(ctx: Ctx, rng: Rng): void {
  // Broad armoured golem; the shield is a separate sprite that turns with it.
  rock(ctx, 55, 64, 40, 34, '#4b4440', '#141011');
  rock(ctx, 55, 36, 20, 16, '#5a514c', '#1b1616');
  ctx.fillStyle = '#6b5f57';
  for (const x of [24, 86]) {
    ctx.beginPath();
    ctx.ellipse(x, 52, 14, 10, 0, 0, Math.PI * 2);
    ctx.fill();
  }
  rock(ctx, 40, 100, 12, 7, '#2b2524', '#0d0b0b');
  rock(ctx, 70, 100, 12, 7, '#2b2524', '#0d0b0b');
  cracks(ctx, rng, 30, 50, 50, 36, 5);
  ctx.fillStyle = '#0b0707';
  ctx.fillRect(43, 32, 24, 6);
  ember(ctx, 49, 35, 3);
  ember(ctx, 61, 35, 3);
}

function hexer(ctx: Ctx, rng: Rng): void {
  // Robed floating caster with a crown of flame and a rune disc behind it.
  ctx.strokeStyle = 'rgba(255,150,80,0.55)';
  ctx.lineWidth = 1.5;
  ctx.beginPath();
  ctx.arc(38, 42, 26, 0, Math.PI * 2);
  ctx.stroke();
  for (let k = 0; k < 8; k++) {
    const a = (k / 8) * Math.PI * 2;
    ctx.beginPath();
    ctx.moveTo(38 + Math.cos(a) * 22, 42 + Math.sin(a) * 22);
    ctx.lineTo(38 + Math.cos(a) * 29, 42 + Math.sin(a) * 29);
    ctx.stroke();
  }
  ctx.fillStyle = '#2c1630';
  ctx.beginPath();
  ctx.moveTo(38, 30);
  ctx.quadraticCurveTo(60, 50, 52, 88);
  ctx.quadraticCurveTo(38, 82, 24, 88);
  ctx.quadraticCurveTo(16, 50, 38, 30);
  ctx.fill();
  rock(ctx, 38, 34, 10, 10, '#4a2a44', '#160a15');
  ember(ctx, 34, 34, 2.4);
  ember(ctx, 42, 34, 2.4);
  for (let k = 0; k < 5; k++) ember(ctx, 28 + k * 5, 22 - (k % 2) * 4, 4.5, 0.85);
  cracks(ctx, rng, 30, 50, 16, 30, 2);
}

function sparkling(ctx: Ctx, rng: Rng): void {
  // A little spiky ember: bright core, dark shell spikes.
  ctx.fillStyle = '#2a140c';
  ctx.beginPath();
  for (let k = 0; k < 16; k++) {
    const a = (k / 16) * Math.PI * 2;
    const r = k % 2 === 0 ? 20 : 11 + rng.float() * 2;
    const x = 22 + Math.cos(a) * r;
    const y = 22 + Math.sin(a) * r;
    if (k === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.closePath();
  ctx.fill();
  ember(ctx, 22, 22, 12);
  ember(ctx, 22, 22, 6);
}

function cinderhulk(ctx: Ctx, rng: Rng): void {
  // The forge's heart walking: a mountain of plates around a furnace chest.
  rock(ctx, 42, 150, 34, 64, '#3d3533', '#100c0c');
  rock(ctx, 198, 150, 34, 64, '#3d3533', '#100c0c');
  rock(ctx, 120, 140, 82, 92, '#4c423f', '#120e0e');
  rock(ctx, 120, 70, 46, 36, '#574b47', '#171212');
  rock(ctx, 84, 232, 26, 14, '#2b2524', '#0b0909');
  rock(ctx, 156, 232, 26, 14, '#2b2524', '#0b0909');
  // Plates.
  ctx.strokeStyle = 'rgba(0,0,0,0.6)';
  ctx.lineWidth = 3;
  for (let k = 0; k < 7; k++) {
    ctx.beginPath();
    ctx.arc(
      120,
      140,
      40 + k * 7,
      Math.PI * (1.1 + rng.float() * 0.2),
      Math.PI * (1.6 + rng.float() * 0.3),
    );
    ctx.stroke();
  }
  cracks(ctx, rng, 50, 90, 140, 120, 12);
  // Furnace mouth (lit separately at runtime).
  ctx.fillStyle = '#0a0505';
  ctx.beginPath();
  ctx.ellipse(120, 140, 30, 24, 0, 0, Math.PI * 2);
  ctx.fill();
  ember(ctx, 120, 140, 22, 0.8);
  ctx.fillStyle = '#0a0505';
  ctx.fillRect(98, 62, 44, 10);
  ember(ctx, 108, 66, 5);
  ember(ctx, 132, 66, 5);
  // Horns of slag.
  ctx.fillStyle = '#2a2220';
  for (const s of [-1, 1]) {
    ctx.beginPath();
    ctx.moveTo(120 + s * 30, 50);
    ctx.quadraticCurveTo(120 + s * 60, 20, 120 + s * 52, 6);
    ctx.quadraticCurveTo(120 + s * 44, 30, 120 + s * 18, 44);
    ctx.fill();
  }
}

interface Spec {
  species: number;
  w: number;
  h: number;
  footX: number;
  footY: number;
  chest: number;
  draw: (ctx: Ctx, rng: Rng) => void;
}

const SPECS: Spec[] = [
  { species: Species.Husk, w: 84, h: 96, footX: 42, footY: 90, chest: 50, draw: husk },
  { species: Species.Slinger, w: 72, h: 92, footX: 35, footY: 87, chest: 50, draw: slinger },
  { species: Species.Bulwark, w: 110, h: 110, footX: 55, footY: 104, chest: 60, draw: bulwark },
  { species: Species.Hexer, w: 76, h: 100, footX: 38, footY: 96, chest: 56, draw: hexer },
  { species: Species.Sparkling, w: 44, h: 44, footX: 22, footY: 40, chest: 18, draw: sparkling },
  {
    species: Species.Cinderhulk,
    w: 240,
    h: 250,
    footX: 120,
    footY: 242,
    chest: 110,
    draw: cinderhulk,
  },
];

export function bakeEnemyArt(): EnemyArt {
  const rng = new Rng(0xe1e3);
  // One atlas for the small bodies keeps them in one texture source; the boss gets its own.
  const bodies: Record<number, BodyArt> = {};
  const atlasW = 84 + 72 + 110 + 76 + 44 + 8;
  const atlas = createBakeCanvas(atlasW, 110, 2);
  let ox = 0;
  const frames: [number, number, number][] = [];
  for (const s of SPECS) {
    if (s.species === Species.Cinderhulk) continue;
    atlas.ctx.save();
    atlas.ctx.translate(ox, 0);
    s.draw(atlas.ctx, rng);
    atlas.ctx.restore();
    frames.push([s.species, ox, s.w]);
    ox += s.w + 2;
  }
  const source = bakeTexture(atlas, 'enemies');
  for (const [species, x, w] of frames) {
    const s = SPECS.find((p) => p.species === species);
    if (!s) continue;
    bodies[species] = {
      texture: new Texture({ source: source.source, frame: new Rectangle(x, 0, w, s.h) }),
      anchorX: s.footX / s.w,
      anchorY: s.footY / s.h,
      chest: s.footY - s.chest,
    };
  }
  const boss = SPECS[SPECS.length - 1];
  const bb = createBakeCanvas(boss.w, boss.h, 2);
  boss.draw(bb.ctx, rng);
  bodies[Species.Cinderhulk] = {
    texture: bakeTexture(bb, 'cinderhulk'),
    anchorX: boss.footX / boss.w,
    anchorY: boss.footY / boss.h,
    chest: boss.footY - boss.chest,
  };

  const shield = createBakeCanvas(34, 92, 2);
  {
    const { ctx } = shield;
    const g = ctx.createLinearGradient(0, 0, 34, 0);
    g.addColorStop(0, '#8a7a6c');
    g.addColorStop(0.5, '#4c4239');
    g.addColorStop(1, '#221c18');
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.roundRect(3, 2, 28, 88, 6);
    ctx.fill();
    ctx.strokeStyle = '#c9a36a';
    ctx.lineWidth = 2;
    ctx.stroke();
    ctx.fillStyle = '#c9a36a';
    for (const y of [16, 46, 76]) ctx.fillRect(8, y, 18, 3);
    ember(ctx, 17, 46, 5, 0.9);
  }
  const barrel = createBakeCanvas(52, 64, 2);
  {
    const { ctx } = barrel;
    const g = ctx.createLinearGradient(4, 0, 48, 0);
    g.addColorStop(0, '#8a5a32');
    g.addColorStop(0.5, '#5c3a20');
    g.addColorStop(1, '#2c1a0e');
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.ellipse(26, 34, 22, 26, 0, 0, Math.PI * 2);
    ctx.fill();
    ctx.fillStyle = '#3a3533';
    for (const y of [18, 34, 50]) ctx.fillRect(6, y - 2, 40, 4);
    ctx.fillStyle = '#16110e';
    ctx.beginPath();
    ctx.ellipse(26, 11, 16, 6, 0, 0, Math.PI * 2);
    ctx.fill();
    ctx.fillStyle = 'rgba(30,20,12,0.9)';
    ctx.beginPath();
    ctx.ellipse(34, 60, 8, 3, 0, 0, Math.PI * 2);
    ctx.fill();
    // A warning daub: an original flame glyph in forge orange.
    ctx.fillStyle = '#ff9a3a';
    ctx.beginPath();
    ctx.moveTo(26, 26);
    ctx.quadraticCurveTo(33, 34, 26, 42);
    ctx.quadraticCurveTo(19, 34, 26, 26);
    ctx.fill();
  }
  const brazier = createBakeCanvas(60, 80, 2);
  {
    const { ctx } = brazier;
    ctx.fillStyle = '#1b1716';
    ctx.fillRect(27, 34, 6, 40);
    ctx.fillRect(14, 72, 32, 6);
    const g = ctx.createLinearGradient(6, 24, 54, 40);
    g.addColorStop(0, '#5a514c');
    g.addColorStop(1, '#151112');
    ctx.fillStyle = g;
    ctx.beginPath();
    ctx.moveTo(6, 24);
    ctx.lineTo(54, 24);
    ctx.lineTo(44, 40);
    ctx.lineTo(16, 40);
    ctx.closePath();
    ctx.fill();
    ember(ctx, 30, 22, 14, 0.9);
  }
  const lava = createBakeCanvas(96, 96, 2);
  {
    radialFill(lava, 48, 48, 48, [
      [0, 'rgba(255,236,170,1)'],
      [0.3, 'rgba(255,150,50,0.95)'],
      [0.62, 'rgba(200,50,20,0.7)'],
      [0.85, 'rgba(40,10,6,0.6)'],
      [1, 'rgba(20,6,4,0)'],
    ]);
    const lrng = new Rng(0x1a7a);
    lava.ctx.strokeStyle = 'rgba(30,8,4,0.55)';
    lava.ctx.lineWidth = 2;
    for (let k = 0; k < 7; k++) {
      lava.ctx.beginPath();
      lava.ctx.arc(
        48 + (lrng.float() - 0.5) * 40,
        48 + (lrng.float() - 0.5) * 40,
        6 + lrng.float() * 10,
        0,
        Math.PI * 2,
      );
      lava.ctx.stroke();
    }
  }
  const meteor = createBakeCanvas(64, 64, 2);
  {
    rock(meteor.ctx, 32, 32, 20, 18, '#5a4a44', '#140d0c');
    cracks(meteor.ctx, rng, 16, 18, 32, 28, 5);
  }
  const furnace = createBakeCanvas(64, 64, 2);
  radialFill(furnace, 32, 32, 32, [
    [0, 'rgba(255,255,255,1)'],
    [0.4, 'rgba(255,255,255,0.6)'],
    [1, 'rgba(255,255,255,0)'],
  ]);
  return {
    bodies,
    shield: bakeTexture(shield, 'shield'),
    barrel: bakeTexture(barrel, 'barrel'),
    brazier: bakeTexture(brazier, 'brazier'),
    lava: bakeTexture(lava, 'lava'),
    meteor: bakeTexture(meteor, 'meteor'),
    furnace: bakeTexture(furnace, 'furnace'),
  };
}
