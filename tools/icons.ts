/**
 * Generates the favicon (and, from Phase 8, the PWA and store icons) from the rune sigil code.
 */

import { drawSigil } from '../src/render/bake/runes.ts';
import { SvgRecorder } from './svgRecorder.ts';

/** Seed of the game's emblem sigil. */
export const EMBLEM_SEED = 0x7a11;

/** The emblem as a square SVG: a gold sigil on a dark rounded tile. */
export function emblemSvg(size = 64): string {
  const recorder = new SvgRecorder();
  const c = size / 2;
  drawSigil(recorder, c, c, size * 0.33, EMBLEM_SEED, {
    stroke: '#f1c96b',
    lineWidth: size * 0.032,
    glyphs: 8,
    starPoints: 8,
  });
  const radius = size * 0.2;
  return [
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${size} ${size}">`,
    '<defs><radialGradient id="g" cx="50%" cy="45%" r="60%">',
    '<stop offset="0" stop-color="#2a2140"/><stop offset="1" stop-color="#0b0a14"/>',
    '</radialGradient></defs>',
    `<rect width="${size}" height="${size}" rx="${radius}" fill="url(#g)"/>`,
    recorder.toSvgElements(),
    '</svg>',
  ].join('');
}

/** data: URL of an SVG, for a <link rel="icon">. */
export function svgDataUrl(svg: string): string {
  return `data:image/svg+xml;base64,${Buffer.from(svg).toString('base64')}`;
}
