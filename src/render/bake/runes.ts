/**
 * Procedural runes: original angular glyphs generated from a seed, never copied from any real or
 * fictional alphabet. Used for the arena sigil, floor inlays and (later) the app icon and spawn
 * circles.
 */

import { Rng } from '../../core/rng.ts';

/**
 * The drawing calls runes use: a subset of CanvasRenderingContext2D, so the same code draws into a
 * canvas at load and into an SVG at build time (favicon and app icons).
 */
export type RuneCanvas = Pick<
  CanvasRenderingContext2D,
  | 'save'
  | 'restore'
  | 'translate'
  | 'rotate'
  | 'beginPath'
  | 'moveTo'
  | 'lineTo'
  | 'arc'
  | 'stroke'
  | 'strokeStyle'
  | 'lineWidth'
  | 'lineCap'
  | 'lineJoin'
>;

/** Grid points a glyph's strokes connect: 3 columns x 4 rows in a unit box. */
const GRID: readonly (readonly [number, number])[] = Array.from({ length: 12 }, (_, i) => [
  (i % 3) / 2,
  Math.floor(i / 3) / 3,
]);

function gcd(a: number, b: number): number {
  return b === 0 ? a : gcd(b, a % b);
}

/** One glyph as stroke segments between grid points. */
export type Glyph = readonly (readonly [number, number])[];

/** Generates a glyph: a vertical stave plus two to three angular strokes. */
export function makeGlyph(rng: Rng): Glyph {
  const strokes: [number, number][] = [];
  const stave = rng.int(3);
  strokes.push([stave, stave + 9]);
  const count = 2 + rng.int(2);
  for (let i = 0; i < count; i++) {
    const a = rng.int(12);
    let b = rng.int(12);
    if (b === a) b = (a + 4) % 12;
    strokes.push([a, b]);
  }
  return strokes;
}

/** Strokes a glyph into a box of the given size, centred on (x, y), rotated by `angle`. */
export function drawGlyph(
  ctx: RuneCanvas,
  glyph: Glyph,
  x: number,
  y: number,
  size: number,
  angle = 0,
): void {
  ctx.save();
  ctx.translate(x, y);
  ctx.rotate(angle);
  const w = size * 0.6;
  const h = size;
  ctx.beginPath();
  for (const [a, b] of glyph) {
    const pa = GRID[a] ?? [0, 0];
    const pb = GRID[b] ?? [0, 0];
    ctx.moveTo(pa[0] * w - w / 2, pa[1] * h - h / 2);
    ctx.lineTo(pb[0] * w - w / 2, pb[1] * h - h / 2);
  }
  ctx.stroke();
  ctx.restore();
}

export interface SigilStyle {
  /** Stroke colour of lines and glyphs. */
  readonly stroke: string;
  /** Width of the main rings in logical units. */
  readonly lineWidth: number;
  /** Number of glyphs around the band. */
  readonly glyphs: number;
  /** Points of the inner star polygon (0 for none). Use 7 or more: fewer reads as real symbols. */
  readonly starPoints: number;
}

/**
 * Draws a rune sigil: two concentric rings with a band of glyphs between them, tick marks and an
 * inner star. Callers set shadow or composite settings on the context for glow or engraving.
 */
export function drawSigil(
  ctx: RuneCanvas,
  cx: number,
  cy: number,
  radius: number,
  seed: number,
  style: SigilStyle,
): void {
  const rng = new Rng(seed);
  ctx.save();
  ctx.strokeStyle = style.stroke;
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';

  const outer = radius;
  const inner = radius * 0.78;
  const core = radius * 0.62;
  ctx.lineWidth = style.lineWidth;
  for (const r of [outer, inner]) {
    ctx.beginPath();
    ctx.arc(cx, cy, r, 0, Math.PI * 2);
    ctx.stroke();
  }
  ctx.lineWidth = style.lineWidth * 0.5;
  ctx.beginPath();
  ctx.arc(cx, cy, core, 0, Math.PI * 2);
  ctx.stroke();

  // Tick marks on the outer ring.
  const ticks = style.glyphs * 4;
  ctx.beginPath();
  for (let i = 0; i < ticks; i++) {
    const a = (i / ticks) * Math.PI * 2;
    const r0 = outer + radius * 0.035;
    const r1 = outer + radius * (i % 4 === 0 ? 0.12 : 0.07);
    ctx.moveTo(cx + Math.cos(a) * r0, cy + Math.sin(a) * r0);
    ctx.lineTo(cx + Math.cos(a) * r1, cy + Math.sin(a) * r1);
  }
  ctx.stroke();

  // Glyph band.
  const band = (outer + inner) / 2;
  const glyphSize = (outer - inner) * 0.62;
  ctx.lineWidth = Math.max(1, style.lineWidth * 0.55);
  for (let i = 0; i < style.glyphs; i++) {
    const a = (i / style.glyphs) * Math.PI * 2;
    drawGlyph(
      ctx,
      makeGlyph(rng),
      cx + Math.cos(a) * band,
      cy + Math.sin(a) * band,
      glyphSize,
      a + Math.PI / 2,
    );
  }

  // Inner star polygon {n/step}; when they share a divisor it is several interleaved polygons.
  if (style.starPoints > 2) {
    const n = style.starPoints;
    const step = n % 2 === 0 ? n / 2 - 1 : Math.floor(n / 2);
    const parts = gcd(n, step);
    const perPart = n / parts;
    ctx.lineWidth = style.lineWidth * 0.6;
    ctx.beginPath();
    for (let p = 0; p < parts; p++) {
      for (let i = 0; i <= perPart; i++) {
        const k = (p + i * step) % n;
        const a = (k / n) * Math.PI * 2 - Math.PI / 2;
        const x = cx + Math.cos(a) * core;
        const y = cy + Math.sin(a) * core;
        if (i === 0) ctx.moveTo(x, y);
        else ctx.lineTo(x, y);
      }
    }
    ctx.stroke();
  }
  ctx.restore();
}
