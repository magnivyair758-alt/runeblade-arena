/**
 * Fighter rig parts (SPEC §7.3), drawn once in code and baked: legs, torso, arms, a hood seen
 * from the front and from behind, glowing eyes, a cape strip for the verlet rope (white, tinted
 * with the team colour), a guard arc and a soft silhouette for afterimages. Drawn facing right;
 * the view flips them for the left.
 */

import type { Texture } from 'pixi.js';
import { bakeTexture, createBakeCanvas, radialFill } from './canvas';

export interface RigArt {
  /** 10 x 24 units, hip at the top centre. */
  readonly leg: Texture;
  /** 32 x 30 units, waist at the bottom centre. */
  readonly torso: Texture;
  /** 9 x 19 units, shoulder at the top centre. */
  readonly arm: Texture;
  /** 30 x 30 units, centred: hood with its opening toward +x. */
  readonly hood: Texture;
  /** The hood from behind. */
  readonly hoodBack: Texture;
  /** Two eye glows, 12 x 6 units, additive. */
  readonly eyes: Texture;
  /** Cape strip for MeshRope: 64 long (neck to hem) x 28 thick, white. */
  readonly cape: Texture;
  /** 80-degree guard arc, 72 x 72 units, pointing along +x, white. */
  readonly guardArc: Texture;
  /** Soft body-shaped glow for dash afterimages, 36 x 72 units. */
  readonly ghost: Texture;
}

const CLOTH = '#2b3042';
const CLOTH_DARK = '#1b1f2c';
const CLOTH_LIGHT = '#3d4560';
const TRIM = '#d9b45a';
const LEATHER = '#4a3426';
const OUTLINE = 'rgba(6,6,12,0.85)';

function roundRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
): void {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.arcTo(x + w, y, x + w, y + h, r);
  ctx.arcTo(x + w, y + h, x, y + h, r);
  ctx.arcTo(x, y + h, x, y, r);
  ctx.arcTo(x, y, x + w, y, r);
  ctx.closePath();
}

function leg(): Texture {
  const b = createBakeCanvas(10, 24, 3);
  const { ctx } = b;
  ctx.lineWidth = 1.2;
  ctx.strokeStyle = OUTLINE;
  roundRect(ctx, 1.5, 0.5, 7, 16, 3);
  ctx.fillStyle = CLOTH_DARK;
  ctx.fill();
  ctx.stroke();
  // Boot.
  roundRect(ctx, 1, 14, 8, 9.5, 3);
  ctx.fillStyle = LEATHER;
  ctx.fill();
  ctx.stroke();
  ctx.fillStyle = 'rgba(255,220,170,0.18)';
  ctx.fillRect(2.5, 15.5, 2, 6);
  return bakeTexture(b, 'rigLeg');
}

function torso(): Texture {
  const b = createBakeCanvas(32, 30, 3);
  const { ctx } = b;
  ctx.lineWidth = 1.4;
  ctx.strokeStyle = OUTLINE;
  // Tunic: broad shoulders narrowing to the belt, a short skirt below.
  ctx.beginPath();
  ctx.moveTo(4, 6);
  ctx.quadraticCurveTo(16, 0, 28, 6);
  ctx.lineTo(25, 22);
  ctx.lineTo(27, 29.3);
  ctx.lineTo(5, 29.3);
  ctx.lineTo(7, 22);
  ctx.closePath();
  const grad = ctx.createLinearGradient(0, 0, 32, 0);
  grad.addColorStop(0, CLOTH_DARK);
  grad.addColorStop(0.55, CLOTH_LIGHT);
  grad.addColorStop(1, CLOTH);
  ctx.fillStyle = grad;
  ctx.fill();
  ctx.stroke();
  // Belt with a buckle.
  ctx.fillStyle = LEATHER;
  ctx.fillRect(6.5, 19, 19, 4);
  ctx.fillStyle = TRIM;
  ctx.fillRect(17, 18.5, 4, 5);
  // Gold trim down the front and on the shoulders.
  ctx.strokeStyle = TRIM;
  ctx.lineWidth = 1.1;
  ctx.beginPath();
  ctx.moveTo(19, 3.5);
  ctx.lineTo(19.5, 18.5);
  ctx.moveTo(20, 23.5);
  ctx.lineTo(21, 29);
  ctx.stroke();
  ctx.strokeStyle = 'rgba(217,180,90,0.6)';
  ctx.beginPath();
  ctx.moveTo(5, 7);
  ctx.quadraticCurveTo(16, 1.6, 27, 7);
  ctx.stroke();
  return bakeTexture(b, 'rigTorso');
}

function arm(): Texture {
  const b = createBakeCanvas(9, 19, 3);
  const { ctx } = b;
  ctx.lineWidth = 1.1;
  ctx.strokeStyle = OUTLINE;
  roundRect(ctx, 1, 0.5, 7, 13, 3.2);
  ctx.fillStyle = CLOTH_LIGHT;
  ctx.fill();
  ctx.stroke();
  // Gauntlet.
  roundRect(ctx, 1.2, 11, 6.6, 7.5, 3);
  ctx.fillStyle = LEATHER;
  ctx.fill();
  ctx.stroke();
  ctx.fillStyle = TRIM;
  ctx.fillRect(1.6, 11, 5.8, 1.4);
  return bakeTexture(b, 'rigArm');
}

function hoodShape(ctx: CanvasRenderingContext2D): void {
  ctx.beginPath();
  ctx.moveTo(15, 2);
  ctx.bezierCurveTo(25, 2, 28.5, 10, 28, 17);
  ctx.bezierCurveTo(27.5, 24, 22, 28.5, 15, 28.5);
  ctx.bezierCurveTo(8, 28.5, 2, 25, 2.5, 17);
  ctx.bezierCurveTo(3, 9, 7, 2.5, 15, 2);
  ctx.closePath();
}

function hood(back: boolean): Texture {
  const b = createBakeCanvas(30, 30, 3);
  const { ctx } = b;
  hoodShape(ctx);
  const grad = ctx.createLinearGradient(0, 0, 30, 30);
  grad.addColorStop(0, CLOTH_LIGHT);
  grad.addColorStop(1, CLOTH_DARK);
  ctx.fillStyle = grad;
  ctx.fill();
  ctx.lineWidth = 1.4;
  ctx.strokeStyle = OUTLINE;
  ctx.stroke();
  if (back) {
    // A seam down the back of the hood.
    ctx.strokeStyle = 'rgba(0,0,0,0.35)';
    ctx.beginPath();
    ctx.moveTo(15, 4);
    ctx.quadraticCurveTo(13.5, 16, 15, 27);
    ctx.stroke();
    return bakeTexture(b, 'rigHoodBack');
  }
  // The dark opening, turned toward the facing side.
  ctx.beginPath();
  ctx.ellipse(18.5, 16.5, 7.2, 8.2, 0, 0, Math.PI * 2);
  ctx.fillStyle = '#07070d';
  ctx.fill();
  ctx.strokeStyle = TRIM;
  ctx.lineWidth = 1.1;
  ctx.stroke();
  return bakeTexture(b, 'rigHood');
}

function eyes(): Texture {
  const b = createBakeCanvas(12, 6, 4);
  for (const x of [3.2, 8.8]) {
    radialFill(b, x, 3, 3, [
      [0, 'rgba(255,255,255,1)'],
      [0.35, 'rgba(255,240,200,0.9)'],
      [1, 'rgba(255,200,120,0)'],
    ]);
  }
  return bakeTexture(b, 'rigEyes');
}

function cape(): Texture {
  const b = createBakeCanvas(64, 28, 3);
  const { ctx } = b;
  // Narrow at the neck (x = 0), widening to the hem (x = 64).
  ctx.beginPath();
  ctx.moveTo(0, 8);
  ctx.lineTo(60, 1);
  ctx.quadraticCurveTo(64, 14, 60, 27);
  ctx.lineTo(0, 20);
  ctx.closePath();
  const grad = ctx.createLinearGradient(0, 0, 64, 0);
  grad.addColorStop(0, 'rgb(150,150,150)');
  grad.addColorStop(0.5, 'rgb(225,225,225)');
  grad.addColorStop(1, 'rgb(190,190,190)');
  ctx.fillStyle = grad;
  ctx.fill();
  ctx.lineWidth = 1.2;
  ctx.strokeStyle = 'rgba(10,10,20,0.8)';
  ctx.stroke();
  // Folds.
  ctx.strokeStyle = 'rgba(0,0,0,0.22)';
  ctx.lineWidth = 1;
  for (const y of [9, 14, 19]) {
    ctx.beginPath();
    ctx.moveTo(10, 14 + (y - 14) * 0.5);
    ctx.lineTo(60, y + (y - 14) * 0.4);
    ctx.stroke();
  }
  // Hem trim.
  ctx.strokeStyle = 'rgba(255,240,200,0.9)';
  ctx.lineWidth = 1.6;
  ctx.beginPath();
  ctx.moveTo(59, 2);
  ctx.quadraticCurveTo(63, 14, 59, 26);
  ctx.stroke();
  return bakeTexture(b, 'rigCape');
}

function guardArc(): Texture {
  const b = createBakeCanvas(72, 72, 2);
  const { ctx } = b;
  const spread = (40 * Math.PI) / 180;
  for (let k = 0; k < 3; k++) {
    ctx.beginPath();
    ctx.arc(36, 36, 30 - k * 3, -spread, spread);
    ctx.strokeStyle = `rgba(255,255,255,${String(0.9 - k * 0.3)})`;
    ctx.lineWidth = 3.5 - k;
    ctx.lineCap = 'round';
    ctx.shadowColor = 'rgba(255,255,255,0.9)';
    ctx.shadowBlur = 6;
    ctx.stroke();
  }
  return bakeTexture(b, 'rigGuard');
}

function ghost(): Texture {
  const b = createBakeCanvas(36, 72, 2);
  const { ctx } = b;
  const grad = ctx.createRadialGradient(18, 40, 2, 18, 40, 30);
  grad.addColorStop(0, 'rgba(255,255,255,0.9)');
  grad.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = grad;
  ctx.beginPath();
  ctx.ellipse(18, 40, 13, 30, 0, 0, Math.PI * 2);
  ctx.fill();
  return bakeTexture(b, 'rigGhost');
}

export function bakeRig(): RigArt {
  return {
    leg: leg(),
    torso: torso(),
    arm: arm(),
    hood: hood(false),
    hoodBack: hood(true),
    eyes: eyes(),
    cape: cape(),
    guardArc: guardArc(),
    ghost: ghost(),
  };
}
