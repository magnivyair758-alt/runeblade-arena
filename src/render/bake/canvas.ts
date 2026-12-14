/**
 * Art baking: vector drawings are rendered once into canvases and uploaded as textures (SPEC §7).
 * Canvas-backed textures survive WebGL context loss: PixiJS re-uploads them from the canvas.
 */

import { CanvasSource, Texture } from 'pixi.js';

export interface BakeCanvas {
  readonly canvas: HTMLCanvasElement;
  readonly ctx: CanvasRenderingContext2D;
  /** Pixels per logical unit. Drawing code works in logical units. */
  readonly scale: number;
  /** Logical size. */
  readonly width: number;
  readonly height: number;
}

/** A canvas of width x height logical units at `scale` pixels per unit. */
export function createBakeCanvas(width: number, height: number, scale: number): BakeCanvas {
  const canvas = document.createElement('canvas');
  canvas.width = Math.max(1, Math.ceil(width * scale));
  canvas.height = Math.max(1, Math.ceil(height * scale));
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Canvas 2D is unavailable');
  ctx.scale(scale, scale);
  return { canvas, ctx, scale, width, height };
}

/** Uploads a baked canvas as a texture whose size is in logical units. */
export function bakeTexture(bake: BakeCanvas, label: string, mipmaps = true): Texture {
  const source = new CanvasSource({
    resource: bake.canvas,
    resolution: bake.scale,
    autoGenerateMipmaps: mipmaps,
    scaleMode: 'linear',
    mipmapFilter: 'linear',
    label,
  });
  return new Texture({ source, label });
}

/** CSS colour from a 0xRRGGBB number and an alpha. */
export function rgba(color: number, alpha = 1): string {
  const r = (color >> 16) & 0xff;
  const g = (color >> 8) & 0xff;
  const b = color & 0xff;
  return `rgba(${r},${g},${b},${alpha})`;
}

/** Linear blend of two 0xRRGGBB colours. */
export function mixColor(a: number, b: number, t: number): number {
  const ar = (a >> 16) & 0xff;
  const ag = (a >> 8) & 0xff;
  const ab = a & 0xff;
  const r = Math.round(ar + (((b >> 16) & 0xff) - ar) * t);
  const g = Math.round(ag + (((b >> 8) & 0xff) - ag) * t);
  const bl = Math.round(ab + ((b & 0xff) - ab) * t);
  return (r << 16) | (g << 8) | bl;
}

/** Fills a radial gradient disc centred in the canvas. Stops are [offset 0-1, css colour]. */
export function radialFill(
  bake: BakeCanvas,
  cx: number,
  cy: number,
  radius: number,
  stops: readonly (readonly [number, string])[],
): void {
  const { ctx } = bake;
  const gradient = ctx.createRadialGradient(cx, cy, 0, cx, cy, radius);
  for (const [offset, color] of stops) gradient.addColorStop(offset, color);
  ctx.fillStyle = gradient;
  ctx.beginPath();
  ctx.arc(cx, cy, radius, 0, Math.PI * 2);
  ctx.fill();
}
