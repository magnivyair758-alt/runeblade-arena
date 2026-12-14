/**
 * The training dummy: a stitched cloth target on an iron-shod post, a gilded rune painted on its
 * chest. Drawn for the 3/4 view and baked once. The texture's anchor point is the post's foot.
 */

import type { Texture } from 'pixi.js';
import { Rng } from '../../core/rng';
import { bakeTexture, createBakeCanvas } from './canvas';
import { drawGlyph, makeGlyph } from './runes';

/** Texture size in world units; the post's foot sits at (40, 112). */
export const DUMMY_SIZE = { width: 80, height: 120, footX: 40, footY: 112 } as const;

export function bakeDummy(): Texture {
  const b = createBakeCanvas(DUMMY_SIZE.width, DUMMY_SIZE.height, 2);
  const { ctx } = b;
  const cx = 40;

  // Post, lit from the left.
  const wood = ctx.createLinearGradient(cx - 5, 0, cx + 5, 0);
  wood.addColorStop(0, '#7a5434');
  wood.addColorStop(0.45, '#5a3a22');
  wood.addColorStop(1, '#2e1d10');
  ctx.fillStyle = wood;
  ctx.fillRect(cx - 4.5, 52, 9, 60);
  ctx.fillStyle = '#3d3a44';
  ctx.fillRect(cx - 7, 102, 14, 7);
  ctx.fillStyle = 'rgba(255,240,210,0.25)';
  ctx.fillRect(cx - 7, 102, 14, 1.5);

  // Cloth body: a rounded sack.
  const body = ctx.createRadialGradient(cx - 9, 46, 3, cx, 56, 30);
  body.addColorStop(0, '#d8c39a');
  body.addColorStop(0.6, '#a88a5e');
  body.addColorStop(1, '#5f4a30');
  ctx.fillStyle = body;
  ctx.beginPath();
  ctx.ellipse(cx, 58, 24, 27, 0, 0, Math.PI * 2);
  ctx.fill();
  ctx.strokeStyle = 'rgba(52,36,20,0.9)';
  ctx.lineWidth = 1.4;
  ctx.stroke();

  // Stitched seams.
  ctx.strokeStyle = 'rgba(70,50,28,0.75)';
  ctx.lineWidth = 1;
  ctx.setLineDash([2.5, 2]);
  ctx.beginPath();
  ctx.ellipse(cx, 58, 17, 27, 0, -Math.PI / 2, Math.PI / 2);
  ctx.stroke();
  ctx.beginPath();
  ctx.moveTo(cx - 22, 66);
  ctx.quadraticCurveTo(cx, 72, cx + 22, 66);
  ctx.stroke();
  ctx.setLineDash([]);

  // Painted target rune.
  ctx.strokeStyle = 'rgba(233,196,106,0.95)';
  ctx.lineWidth = 2;
  ctx.beginPath();
  ctx.arc(cx, 55, 10, 0, Math.PI * 2);
  ctx.stroke();
  ctx.lineWidth = 1.6;
  ctx.lineCap = 'round';
  drawGlyph(ctx, makeGlyph(new Rng(0xd011)), cx, 55, 12);

  // Head.
  const head = ctx.createRadialGradient(cx - 4, 18, 1, cx, 22, 13);
  head.addColorStop(0, '#dcc8a0');
  head.addColorStop(1, '#7d6440');
  ctx.fillStyle = head;
  ctx.beginPath();
  ctx.arc(cx, 22, 12, 0, Math.PI * 2);
  ctx.fill();
  ctx.strokeStyle = 'rgba(52,36,20,0.9)';
  ctx.lineWidth = 1.2;
  ctx.stroke();
  // Rope tie at the neck.
  ctx.fillStyle = '#8c6a3c';
  ctx.fillRect(cx - 7, 32, 14, 3.5);
  return bakeTexture(b, 'dummy');
}
