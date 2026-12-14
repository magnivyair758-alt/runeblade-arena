/**
 * The game's emblem, generated from the rune sigil code (SPEC §7.6): favicon, Android launcher
 * icons (square, round, adaptive foreground) and splash screens. Later the PWA and store icons.
 */

import { drawSigil } from '../src/render/bake/runes.ts';
import { SvgRecorder } from './svgRecorder.ts';

/** Seed of the game's emblem sigil. */
export const EMBLEM_SEED = 0x7a11;

const GOLD = '#f1c96b';
const NIGHT = '#07060d';

/** The sigil's strokes, centred on (c, c), as SVG elements. */
function sigil(cx: number, cy: number, radius: number): string {
  const recorder = new SvgRecorder();
  drawSigil(recorder, cx, cy, radius, EMBLEM_SEED, {
    stroke: GOLD,
    lineWidth: radius * 0.097,
    glyphs: 8,
    starPoints: 8,
  });
  return recorder.toSvgElements();
}

/** A soft golden glow behind the strokes; `blur` in viewBox units. */
function glowFilter(id: string, blur: number): string {
  return (
    `<filter id="${id}" x="-50%" y="-50%" width="200%" height="200%">` +
    `<feGaussianBlur stdDeviation="${blur}" result="b"/>` +
    '<feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge></filter>'
  );
}

const tileGradient =
  '<radialGradient id="tile" cx="50%" cy="42%" r="62%">' +
  '<stop offset="0" stop-color="#2a2140"/><stop offset="1" stop-color="#0b0a14"/></radialGradient>';

function svg(width: number, height: number, body: string, pixels?: [number, number]): string {
  const size = pixels ? ` width="${pixels[0]}" height="${pixels[1]}"` : '';
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${width} ${height}"${size}>${body}</svg>`;
}

/** Square emblem: the sigil on a dark rounded tile (favicon, legacy launcher icon). */
export function emblemSvg(size = 64, pixels?: number): string {
  const c = size / 2;
  return svg(
    size,
    size,
    `<defs>${tileGradient}</defs>` +
      `<rect width="${size}" height="${size}" rx="${size * 0.2}" fill="url(#tile)"/>` +
      sigil(c, c, size * 0.33),
    pixels ? [pixels, pixels] : undefined,
  );
}

/** Round emblem for launchers that use circular icons. */
export function roundEmblemSvg(size: number, pixels?: number): string {
  const c = size / 2;
  return svg(
    size,
    size,
    `<defs>${tileGradient}</defs><circle cx="${c}" cy="${c}" r="${c}" fill="url(#tile)"/>` +
      sigil(c, c, size * 0.31),
    pixels ? [pixels, pixels] : undefined,
  );
}

/**
 * Adaptive icon foreground (108 units, transparent): the glowing sigil inside the 66-unit safe
 * zone, so every launcher mask (circle, squircle, teardrop) keeps it whole.
 */
export function adaptiveForegroundSvg(pixels: number): string {
  const size = 108;
  const c = size / 2;
  return svg(
    size,
    size,
    `<defs>${glowFilter('glow', 1.6)}</defs><g filter="url(#glow)">${sigil(c, c, 26)}</g>`,
    [pixels, pixels],
  );
}

/** Splash screen: the glowing sigil in a pool of light on the game's night background. */
export function splashSvg(width: number, height: number): string {
  const c = Math.min(width, height);
  const radius = c * 0.2;
  return svg(
    width,
    height,
    '<defs>' +
      '<radialGradient id="pool" cx="50%" cy="50%" r="50%">' +
      '<stop offset="0" stop-color="#3a2a1c" stop-opacity="0.9"/>' +
      `<stop offset="1" stop-color="${NIGHT}" stop-opacity="0"/></radialGradient>` +
      glowFilter('glow', radius * 0.05) +
      '</defs>' +
      `<rect width="${width}" height="${height}" fill="${NIGHT}"/>` +
      `<circle cx="${width / 2}" cy="${height / 2}" r="${radius * 2.4}" fill="url(#pool)"/>` +
      `<g filter="url(#glow)">${sigil(width / 2, height / 2, radius)}</g>`,
    [width, height],
  );
}

/** data: URL of an SVG, for a <link rel="icon">. */
export function svgDataUrl(markup: string): string {
  return `data:image/svg+xml;base64,${Buffer.from(markup).toString('base64')}`;
}
