/**
 * Procedural arena floor (SPEC §7.4): noise-grained stone tiles, cracks, rune inlays, an engraved
 * central sigil and rim-lit walls, baked into chunk textures at load.
 */

import type { Texture } from 'pixi.js';
import type { ArenaDef } from '../../content/arenas';
import { Rng } from '../../core/rng';
import { bakeTexture, createBakeCanvas, mixColor, rgba } from './canvas';
import { drawGlyph, drawSigil, makeGlyph, type Glyph } from './runes';

export interface FloorChunk {
  readonly texture: Texture;
  /** World position of the chunk's top-left corner. */
  readonly x: number;
  readonly y: number;
}

export interface BakedFloor {
  readonly chunks: readonly FloorChunk[];
  /** Glowing copy of the central sigil (white, tinted at runtime), centred on the arena. */
  readonly sigilGlow: Texture;
  readonly sigilRadius: number;
}

const CHUNK = 512;
const SIGIL_RADIUS = 300;
/** Wall top surface; the rest of the wall band is the front face of the top wall. */
const FACE = 36;

interface Tile {
  readonly x: number;
  readonly y: number;
  readonly w: number;
  readonly h: number;
  readonly color: number;
  readonly crack: readonly number[] | null;
  readonly glyph: Glyph | null;
}

/** Tileable multi-octave value noise as a greyscale canvas. */
function noiseCanvas(seed: number): HTMLCanvasElement {
  const size = 128;
  const rng = new Rng(seed);
  const values = new Float32Array(size * size);
  const octaves: readonly [number, number][] = [
    [4, 0.45],
    [8, 0.25],
    [16, 0.18],
    [32, 0.12],
  ];
  for (const [cells, weight] of octaves) {
    const lattice = Float32Array.from({ length: cells * cells }, () => rng.float());
    const step = size / cells;
    for (let py = 0; py < size; py++) {
      const gy = py / step;
      const y0 = Math.floor(gy);
      const ty = gy - y0;
      const sy = ty * ty * (3 - 2 * ty);
      for (let px = 0; px < size; px++) {
        const gx = px / step;
        const x0 = Math.floor(gx);
        const tx = gx - x0;
        const sx = tx * tx * (3 - 2 * tx);
        const x1 = (x0 + 1) % cells;
        const y1 = (y0 + 1) % cells;
        const a = lattice[y0 * cells + x0];
        const b = lattice[y0 * cells + x1];
        const c = lattice[y1 * cells + x0];
        const d = lattice[y1 * cells + x1];
        const top = a + (b - a) * sx;
        const bottom = c + (d - c) * sx;
        values[py * size + px] += (top + (bottom - top) * sy) * weight;
      }
    }
  }
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D is unavailable');
  const image = ctx.createImageData(size, size);
  for (let i = 0; i < values.length; i++) {
    const v = Math.round(values[i] * 255);
    image.data[i * 4] = v;
    image.data[i * 4 + 1] = v;
    image.data[i * 4 + 2] = v;
    image.data[i * 4 + 3] = 255;
  }
  ctx.putImageData(image, 0, 0);
  return canvas;
}

/** Lays out the floor: whole tiles, some split in halves or quarters, with per-tile details. */
function layoutTiles(arena: ArenaDef, rng: Rng): Tile[] {
  const { tile, palette } = arena;
  const tiles: Tile[] = [];
  const push = (x: number, y: number, w: number, h: number): void => {
    const shade = 0.5 + rng.float() * 0.3;
    let color = mixColor(palette.floor, palette.stone, shade);
    if (rng.chance(0.2)) color = mixColor(color, palette.ambient, 0.07);
    let crack: number[] | null = null;
    if (rng.chance(0.16)) {
      crack = [];
      let cx = x + rng.range(0.15, 0.85) * w;
      let cy = y;
      for (let i = 0; i < 5 && cy < y + h; i++) {
        crack.push(cx, cy);
        cx = Math.min(x + w - 4, Math.max(x + 4, cx + rng.range(-14, 14)));
        cy += rng.range(10, h / 3);
      }
    }
    const glyph = w === tile && h === tile && rng.chance(0.05) ? makeGlyph(rng) : null;
    tiles.push({ x, y, w, h, color, crack, glyph });
  };
  for (let y = 0; y < arena.height; y += tile) {
    for (let x = 0; x < arena.width; x += tile) {
      const roll = rng.float();
      const half = tile / 2;
      if (roll < 0.12) {
        push(x, y, half, tile);
        push(x + half, y, half, tile);
      } else if (roll < 0.22) {
        for (let q = 0; q < 4; q++)
          push(x + (q % 2) * half, y + Math.floor(q / 2) * half, half, half);
      } else {
        push(x, y, tile, tile);
      }
    }
  }
  return tiles;
}

function drawTiles(
  ctx: CanvasRenderingContext2D,
  tiles: readonly Tile[],
  rune: number,
  x0: number,
  y0: number,
  x1: number,
  y1: number,
): void {
  const inset = 1.6;
  for (const t of tiles) {
    if (t.x > x1 || t.y > y1 || t.x + t.w < x0 || t.y + t.h < y0) continue;
    const w = t.w - inset * 2;
    const h = t.h - inset * 2;
    const x = t.x + inset;
    const y = t.y + inset;
    ctx.fillStyle = rgba(t.color);
    ctx.fillRect(x, y, w, h);
    // Bevel: light from the upper left.
    ctx.fillStyle = 'rgba(255,238,214,0.06)';
    ctx.fillRect(x, y, w, 2.5);
    ctx.fillRect(x, y, 2.5, h);
    ctx.fillStyle = 'rgba(0,0,0,0.28)';
    ctx.fillRect(x, y + h - 3, w, 3);
    ctx.fillRect(x + w - 3, y, 3, h);
    if (t.crack) {
      ctx.beginPath();
      for (let i = 0; i < t.crack.length; i += 2) {
        if (i === 0) ctx.moveTo(t.crack[i], t.crack[i + 1]);
        else ctx.lineTo(t.crack[i], t.crack[i + 1]);
      }
      ctx.strokeStyle = 'rgba(0,0,0,0.6)';
      ctx.lineWidth = 1.4;
      ctx.stroke();
      ctx.translate(0.9, 0.9);
      ctx.strokeStyle = 'rgba(255,240,220,0.05)';
      ctx.lineWidth = 0.8;
      ctx.stroke();
      ctx.translate(-0.9, -0.9);
    }
    if (t.glyph) {
      ctx.lineCap = 'round';
      ctx.strokeStyle = 'rgba(0,0,0,0.55)';
      ctx.lineWidth = 3;
      drawGlyph(ctx, t.glyph, t.x + t.w / 2, t.y + t.h / 2, t.h * 0.5);
      ctx.strokeStyle = rgba(rune, 0.2);
      ctx.lineWidth = 1.1;
      drawGlyph(ctx, t.glyph, t.x + t.w / 2, t.y + t.h / 2, t.h * 0.5);
    }
  }
}

function drawLighting(ctx: CanvasRenderingContext2D, arena: ArenaDef): void {
  const cx = arena.width / 2;
  const cy = arena.height / 2;
  const { palette } = arena;
  // Cool ambient light over the room, warm light spilling from the sigil, darkness at the walls.
  const glow = ctx.createRadialGradient(cx, cy, 0, cx, cy, 1200);
  glow.addColorStop(0, rgba(palette.ambient, 0.13));
  glow.addColorStop(1, rgba(palette.ambient, 0));
  ctx.fillStyle = glow;
  ctx.fillRect(0, 0, arena.width, arena.height);
  ctx.save();
  ctx.globalCompositeOperation = 'lighter';
  const warm = ctx.createRadialGradient(cx, cy, 0, cx, cy, 560);
  warm.addColorStop(0, rgba(palette.rune, 0.1));
  warm.addColorStop(0.6, rgba(palette.rune, 0.035));
  warm.addColorStop(1, rgba(palette.rune, 0));
  ctx.fillStyle = warm;
  ctx.fillRect(cx - 560, cy - 560, 1120, 1120);
  ctx.restore();
  const dark = ctx.createRadialGradient(cx, cy, 360, cx, cy, 1320);
  dark.addColorStop(0, 'rgba(2,1,6,0)');
  dark.addColorStop(0.55, 'rgba(2,1,6,0.32)');
  dark.addColorStop(1, 'rgba(2,1,6,0.72)');
  ctx.fillStyle = dark;
  ctx.fillRect(0, 0, arena.width, arena.height);
  // Shadow cast by the top wall onto the floor.
  const shade = ctx.createLinearGradient(0, 0, 0, 70);
  shade.addColorStop(0, 'rgba(0,0,0,0.55)');
  shade.addColorStop(1, 'rgba(0,0,0,0)');
  ctx.fillStyle = shade;
  ctx.fillRect(0, 0, arena.width, 70);
}

function drawWalls(ctx: CanvasRenderingContext2D, arena: ArenaDef, rng: Rng): void {
  const { width, height, wall, palette } = arena;
  const top = mixColor(palette.mortar, palette.stone, 0.62);
  ctx.fillStyle = rgba(palette.mortar);
  ctx.fillRect(-wall, -wall, width + wall * 2, wall);
  ctx.fillRect(-wall, height, width + wall * 2, wall);
  ctx.fillRect(-wall, 0, wall, height);
  ctx.fillRect(width, 0, wall, height);
  // Brick courses on the wall tops.
  const brickH = 30;
  const brickW = 72;
  const course = (x0: number, y0: number, w: number, h: number): void => {
    for (let y = y0, row = 0; y < y0 + h - 1; y += brickH, row++) {
      const offset = row % 2 === 0 ? 0 : -brickW / 2;
      for (let x = x0 + offset; x < x0 + w; x += brickW) {
        const bx = Math.max(x, x0) + 1.5;
        const bw = Math.min(x + brickW, x0 + w) - Math.max(x, x0) - 3;
        const bh = Math.min(brickH, y0 + h - y) - 3;
        if (bw <= 2 || bh <= 2) continue;
        ctx.fillStyle = rgba(mixColor(top, palette.floor, rng.float() * 0.45));
        ctx.fillRect(bx, y + 1.5, bw, bh);
        ctx.fillStyle = 'rgba(255,236,210,0.05)';
        ctx.fillRect(bx, y + 1.5, bw, 2);
      }
    }
  };
  course(-wall, -wall, width + wall * 2, wall - FACE);
  course(-wall, height + 4, width + wall * 2, wall - 4);
  course(-wall, -FACE, wall - 4, height + FACE);
  course(width + 4, -FACE, wall - 4, height + FACE);
  // Front face of the top wall, seen at the 3/4 tilt.
  const face = ctx.createLinearGradient(0, -FACE, 0, 0);
  face.addColorStop(0, rgba(mixColor(palette.stone, palette.rim, 0.12)));
  face.addColorStop(1, rgba(palette.mortar));
  ctx.fillStyle = face;
  ctx.fillRect(0, -FACE, width, FACE);
  ctx.fillStyle = 'rgba(0,0,0,0.35)';
  for (let x = 48; x < width; x += 96) ctx.fillRect(x, -FACE, 2, FACE);
  // Rim light along the wall tops' inner edges.
  ctx.save();
  ctx.shadowColor = rgba(palette.rim, 0.9);
  ctx.shadowBlur = 10;
  ctx.strokeStyle = rgba(palette.rim, 0.75);
  ctx.lineWidth = 2;
  ctx.beginPath();
  ctx.moveTo(0, height);
  ctx.lineTo(0, -FACE);
  ctx.lineTo(width, -FACE);
  ctx.lineTo(width, height);
  ctx.lineTo(0, height);
  ctx.stroke();
  ctx.restore();
}

/**
 * Bakes the floor of an arena into 512-unit chunks at `resolution` pixels per unit.
 * Everything is drawn in world units, so chunk seams line up exactly.
 */
export function bakeArenaFloor(arena: ArenaDef, resolution: number): BakedFloor {
  const rng = new Rng(arena.artSeed);
  const tiles = layoutTiles(arena, rng);
  const noise = noiseCanvas(arena.artSeed ^ 0x9e37);
  const sigilSeed = arena.artSeed ^ 0x51c1;
  const left = -arena.wall;
  const topY = -arena.wall;
  const right = arena.width + arena.wall;
  const bottom = arena.height + arena.wall;
  const chunks: FloorChunk[] = [];

  for (let cy = topY; cy < bottom; cy += CHUNK) {
    for (let cx = left; cx < right; cx += CHUNK) {
      const w = Math.min(CHUNK, right - cx);
      const h = Math.min(CHUNK, bottom - cy);
      const bake = createBakeCanvas(w, h, resolution);
      const { ctx } = bake;
      ctx.translate(-cx, -cy);
      ctx.fillStyle = rgba(arena.palette.mortar);
      ctx.fillRect(cx, cy, w, h);
      drawTiles(ctx, tiles, arena.palette.rune, cx, cy, cx + w, cy + h);
      // Stone grain: world-aligned noise, one noise pixel per 2.5 units at any resolution.
      const pattern = ctx.createPattern(noise, 'repeat');
      if (pattern) {
        pattern.setTransform(new DOMMatrix([2.5, 0, 0, 2.5, 0, 0]));
        ctx.save();
        ctx.globalCompositeOperation = 'overlay';
        ctx.globalAlpha = 0.32;
        ctx.fillStyle = pattern;
        ctx.fillRect(cx, cy, w, h);
        ctx.restore();
      }
      // Engraved sigil: a dark groove with a faint gilded line inside.
      const sx = arena.width / 2;
      const sy = arena.height / 2;
      drawSigil(ctx, sx, sy, SIGIL_RADIUS, sigilSeed, {
        stroke: 'rgba(0,0,0,0.6)',
        lineWidth: 7,
        glyphs: 16,
        starPoints: 8,
      });
      drawSigil(ctx, sx, sy, SIGIL_RADIUS, sigilSeed, {
        stroke: rgba(arena.palette.rune, 0.22),
        lineWidth: 2.4,
        glyphs: 16,
        starPoints: 8,
      });
      drawLighting(ctx, arena);
      drawWalls(ctx, arena, new Rng(arena.artSeed ^ 0x3a11));
      chunks.push({ texture: bakeTexture(bake, `floor ${cx},${cy}`), x: cx, y: cy });
    }
  }

  // The glowing sigil overlay: white strokes with a blur halo, tinted and pulsed at runtime.
  const size = SIGIL_RADIUS * 2 + 80;
  const glow = createBakeCanvas(size, size, Math.min(1, resolution));
  const passes: readonly [number, number, string][] = [
    [34, 5, 'rgba(255,255,255,0.45)'],
    [10, 2.6, 'rgba(255,255,255,0.95)'],
  ];
  for (const [blur, width, stroke] of passes) {
    glow.ctx.shadowColor = 'rgba(255,255,255,1)';
    glow.ctx.shadowBlur = blur * glow.scale;
    drawSigil(glow.ctx, size / 2, size / 2, SIGIL_RADIUS, sigilSeed, {
      stroke,
      lineWidth: width,
      glyphs: 16,
      starPoints: 8,
    });
  }
  return { chunks, sigilGlow: bakeTexture(glow, 'sigilGlow'), sigilRadius: SIGIL_RADIUS };
}
