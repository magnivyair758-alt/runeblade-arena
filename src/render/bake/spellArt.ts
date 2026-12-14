/**
 * Baked spell art (SPEC §7, §8): spell icons for buttons and the spell bar, projectile sprites,
 * the Arcane Staff, Blade Tempest blades, the ice shell of Frozen targets, and ground props
 * (oil, grass, scorch). Original drawings; no real-world symbols.
 */

import type { Texture } from 'pixi.js';
import { ELEMENT_COLORS } from '../../config/colors';
import { Rng } from '../../core/rng';
import { bakeTexture, createBakeCanvas, radialFill, rgba, type BakeCanvas } from './canvas';
import { glow, spellIcons } from './spellIcons';

export interface SpellArt {
  /** Round icons by spell id, 96 CSS px. */
  readonly icons: Readonly<Record<number, Texture | undefined>>;
  readonly fireCore: Texture;
  readonly iceShard: Texture;
  readonly arcaneBolt: Texture;
  /** A wave front along y, travelling toward +x; 256 units wide. */
  readonly waveCrest: Texture;
  readonly blade: Texture;
  readonly staff: Texture;
  /** Ice block around a Frozen dummy, same size and foot point as the dummy art. */
  readonly iceShell: Texture;
  readonly scorch: Texture;
  readonly oil: Texture;
  readonly grass: Texture;
}

function simple(w: number, h: number, label: string, draw: (b: BakeCanvas) => void): Texture {
  const b = createBakeCanvas(w, h, 2);
  draw(b);
  return bakeTexture(b, label);
}

/** An irregular blob outline around (cx, cy). */
function blob(
  ctx: CanvasRenderingContext2D,
  rng: Rng,
  cx: number,
  cy: number,
  r: number,
  wobble: number,
): void {
  ctx.beginPath();
  const n = 14;
  for (let k = 0; k <= n; k++) {
    const a = (k / n) * Math.PI * 2;
    const rr = r * (1 - wobble + rng.float() * wobble * 2);
    const x = cx + Math.cos(a) * rr;
    const y = cy + Math.sin(a) * rr * 0.72;
    if (k === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  }
  ctx.closePath();
}

export function bakeSpellArt(): SpellArt {
  const rng = new Rng(0x5be11);
  return {
    icons: spellIcons(),
    fireCore: simple(64, 64, 'fireCore', (b) => {
      radialFill(b, 32, 32, 32, [
        [0, 'rgba(255,255,240,1)'],
        [0.25, 'rgba(255,228,150,1)'],
        [0.55, 'rgba(255,130,50,0.75)'],
        [1, 'rgba(255,80,20,0)'],
      ]);
    }),
    iceShard: simple(48, 16, 'iceShard', ({ ctx }) => {
      ctx.fillStyle = 'rgba(200,245,255,0.9)';
      ctx.beginPath();
      ctx.moveTo(47, 8);
      ctx.lineTo(20, 1);
      ctx.lineTo(1, 8);
      ctx.lineTo(20, 15);
      ctx.closePath();
      ctx.fill();
      ctx.fillStyle = '#ffffff';
      ctx.beginPath();
      ctx.moveTo(47, 8);
      ctx.lineTo(20, 3);
      ctx.lineTo(8, 8);
      ctx.closePath();
      ctx.fill();
    }),
    arcaneBolt: simple(32, 32, 'arcaneBolt', (b) => {
      radialFill(b, 16, 16, 16, [
        [0, 'rgba(255,255,255,1)'],
        [0.3, 'rgba(255,190,245,0.9)'],
        [1, 'rgba(255,79,216,0)'],
      ]);
      const { ctx } = b;
      ctx.fillStyle = '#ffffff';
      ctx.beginPath();
      ctx.moveTo(16, 7);
      ctx.lineTo(20, 16);
      ctx.lineTo(16, 25);
      ctx.lineTo(12, 16);
      ctx.closePath();
      ctx.fill();
    }),
    waveCrest: simple(72, 256, 'waveCrest', ({ ctx }) => {
      // Foam crest at +x, water body trailing toward -x; tapered at both ends.
      for (let y = 0; y < 256; y += 2) {
        const t = Math.sin((y / 256) * Math.PI);
        const len = 20 + 46 * t;
        const g = ctx.createLinearGradient(72 - len, 0, 72, 0);
        g.addColorStop(0, 'rgba(58,123,255,0)');
        g.addColorStop(0.6, `rgba(120,170,255,${0.55 * t})`);
        g.addColorStop(0.9, `rgba(230,245,255,${0.95 * t})`);
        g.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = g;
        ctx.fillRect(72 - len, y, len, 2.5);
      }
    }),
    blade: simple(48, 14, 'tempestBlade', ({ ctx }) => {
      glow(ctx, 0xffe3a3, 4);
      ctx.fillStyle = '#fff6e0';
      ctx.beginPath();
      ctx.moveTo(46, 7);
      ctx.lineTo(30, 2);
      ctx.lineTo(6, 4);
      ctx.lineTo(6, 10);
      ctx.lineTo(30, 12);
      ctx.closePath();
      ctx.fill();
      ctx.fillStyle = '#e9c46a';
      ctx.fillRect(1, 3, 6, 8);
    }),
    staff: simple(120, 20, 'staff', ({ ctx }) => {
      ctx.fillStyle = '#6b4a2f';
      ctx.fillRect(2, 8, 96, 4);
      ctx.fillStyle = '#e9c46a';
      for (const x of [20, 60, 92]) ctx.fillRect(x, 7, 3, 6);
      const g = ctx.createRadialGradient(108, 10, 1, 108, 10, 10);
      g.addColorStop(0, '#ffffff');
      g.addColorStop(0.5, rgba(ELEMENT_COLORS.arcane.glow));
      g.addColorStop(1, rgba(ELEMENT_COLORS.arcane.core, 0));
      ctx.fillStyle = g;
      ctx.beginPath();
      ctx.arc(108, 10, 10, 0, Math.PI * 2);
      ctx.fill();
    }),
    iceShell: simple(80, 120, 'iceShell', ({ ctx }) => {
      ctx.fillStyle = 'rgba(190,240,255,0.42)';
      ctx.strokeStyle = 'rgba(240,252,255,0.9)';
      ctx.lineWidth = 1.5;
      ctx.beginPath();
      ctx.moveTo(14, 114);
      ctx.lineTo(8, 70);
      ctx.lineTo(16, 22);
      ctx.lineTo(38, 6);
      ctx.lineTo(64, 18);
      ctx.lineTo(73, 66);
      ctx.lineTo(66, 114);
      ctx.closePath();
      ctx.fill();
      ctx.stroke();
      // Facets and cracks.
      ctx.strokeStyle = 'rgba(255,255,255,0.7)';
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.moveTo(16, 22);
      ctx.lineTo(34, 54);
      ctx.lineTo(64, 18);
      ctx.moveTo(34, 54);
      ctx.lineTo(28, 112);
      ctx.moveTo(34, 54);
      ctx.lineTo(70, 80);
      ctx.moveTo(8, 70);
      ctx.lineTo(22, 78);
      ctx.stroke();
      ctx.fillStyle = 'rgba(255,255,255,0.35)';
      ctx.beginPath();
      ctx.moveTo(18, 26);
      ctx.lineTo(30, 50);
      ctx.lineTo(14, 66);
      ctx.closePath();
      ctx.fill();
    }),
    scorch: simple(96, 96, 'scorch', (b) => {
      radialFill(b, 48, 48, 48, [
        [0, 'rgba(10,6,4,0.85)'],
        [0.55, 'rgba(24,14,8,0.5)'],
        [1, 'rgba(24,14,8,0)'],
      ]);
    }),
    oil: simple(200, 150, 'oil', ({ ctx }) => {
      ctx.fillStyle = 'rgba(14,10,8,0.92)';
      blob(ctx, rng, 100, 75, 96, 0.12);
      ctx.fill();
      // Rainbow-tinged gloss on top.
      const sheen = ctx.createLinearGradient(40, 40, 160, 110);
      sheen.addColorStop(0, 'rgba(120,90,160,0.25)');
      sheen.addColorStop(0.5, 'rgba(70,140,130,0.18)');
      sheen.addColorStop(1, 'rgba(160,120,60,0.2)');
      ctx.fillStyle = sheen;
      blob(ctx, rng, 96, 70, 70, 0.15);
      ctx.fill();
      ctx.fillStyle = 'rgba(255,255,255,0.22)';
      ctx.beginPath();
      ctx.ellipse(72, 52, 24, 7, -0.3, 0, Math.PI * 2);
      ctx.fill();
    }),
    grass: simple(160, 120, 'grass', ({ ctx }) => {
      ctx.fillStyle = 'rgba(34,58,26,0.55)';
      blob(ctx, rng, 80, 64, 74, 0.1);
      ctx.fill();
      ctx.lineCap = 'round';
      for (let k = 0; k < 150; k++) {
        const a = rng.float() * Math.PI * 2;
        const d = Math.sqrt(rng.float()) * 66;
        const x = 80 + Math.cos(a) * d;
        const y = 66 + Math.sin(a) * d * 0.72;
        const h = 7 + rng.float() * 12;
        const lean = (rng.float() - 0.5) * 7;
        ctx.strokeStyle = `rgba(${70 + rng.int(60)},${130 + rng.int(70)},${50 + rng.int(40)},0.9)`;
        ctx.lineWidth = 1.4 + rng.float();
        ctx.beginPath();
        ctx.moveTo(x, y);
        ctx.quadraticCurveTo(x + lean * 0.3, y - h * 0.6, x + lean, y - h);
        ctx.stroke();
      }
      // A few vines curling through.
      ctx.strokeStyle = 'rgba(60,110,40,0.9)';
      ctx.lineWidth = 2.2;
      for (let v = 0; v < 3; v++) {
        ctx.beginPath();
        let x = 20 + rng.float() * 30;
        let y = 50 + rng.float() * 30;
        ctx.moveTo(x, y);
        for (let s = 0; s < 4; s++) {
          const nx = x + 25 + rng.float() * 10;
          const ny = y + (rng.float() - 0.5) * 30;
          ctx.quadraticCurveTo((x + nx) / 2, y - 14, nx, ny);
          x = nx;
          y = ny;
        }
        ctx.stroke();
      }
    }),
  };
}
