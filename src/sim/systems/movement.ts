/**
 * Locomotion for every actor: steering toward the stick direction (scaled while attacking), dash
 * velocity, knockback that decays on its own, arena walls, and separation between actors.
 * Numbers come from TUNING and the attack data.
 */

import { Mod } from '../../content/boons';
import { Species } from '../../content/enemies';
import { BLADE_TEMPEST } from '../../content/spells';
import { mod } from './damage';
import { wallBang } from './defeat';
import { STATUS } from '../../content/statuses';
import { AXIS_MAX, type InputFrame } from '../../core/inputFrame';
import { secondsToTicks, TUNING } from '../../content/tuning';
import { Action, ActorKind, type ActorStore } from '../actors';
import { DASH_SPEED } from './actions';
import type { World } from '../world';

const DUMMY_RETURN_TICKS = secondsToTicks(TUNING.dummy.resetS / 2);

/** Steers (vx, vy) of actor i toward (tx, ty) with the given acceleration and friction. */
function steer(
  a: ActorStore,
  i: number,
  tx: number,
  ty: number,
  dt: number,
  hasInput: boolean,
): void {
  let vx = a.vx[i];
  let vy = a.vy[i];
  if (hasInput) {
    const dx = tx - vx;
    const dy = ty - vy;
    const dlen = Math.sqrt(dx * dx + dy * dy);
    const maxDelta = TUNING.fighter.acceleration * dt;
    if (dlen <= maxDelta) {
      vx = tx;
      vy = ty;
    } else {
      vx += (dx / dlen) * maxDelta;
      vy += (dy / dlen) * maxDelta;
    }
  } else {
    const speed = Math.sqrt(vx * vx + vy * vy);
    const drop = TUNING.fighter.friction * dt;
    if (speed <= drop) {
      vx = 0;
      vy = 0;
    } else {
      const k = (speed - drop) / speed;
      vx *= k;
      vy *= k;
    }
  }
  a.vx[i] = vx;
  a.vy[i] = vy;
}

function decayKnockback(a: ActorStore, i: number, dt: number): void {
  const kx = a.kvx[i];
  const ky = a.kvy[i];
  if (kx === 0 && ky === 0) return;
  const speed = Math.sqrt(kx * kx + ky * ky);
  const drop = TUNING.knockback.decay * dt;
  if (speed <= drop) {
    a.kvx[i] = 0;
    a.kvy[i] = 0;
  } else {
    const k = (speed - drop) / speed;
    a.kvx[i] = kx * k;
    a.kvy[i] = ky * k;
  }
}

function playerInputTarget(
  world: World,
  slot: number,
  i: number,
  input: InputFrame | undefined,
  dt: number,
): void {
  const a = world.actors;
  let mx = input ? input.moveX / AXIS_MAX : 0;
  let my = input ? input.moveY / AXIS_MAX : 0;
  const mag = Math.sqrt(mx * mx + my * my);
  if (mag > 1) {
    mx /= mag;
    my /= mag;
  }
  let speed = TUNING.fighter.moveSpeed;
  if (a.disabled(i) || a.rooted[i] > 0 || a.hp[i] <= 0) {
    // Frozen, shocked and rooted fighters stand still (knockback still moves them).
    steer(a, i, 0, 0, dt, false);
    return;
  }
  speed *= 1 + mod(world, slot, Mod.MoveSpeed);
  if (a.chilled[i] > 0) speed *= 1 - STATUS.chilled.slow;
  if (world.tempest[slot] > 0) speed *= 1 + BLADE_TEMPEST.moveBonus;
  switch (a.action[i]) {
    case Action.Dash:
      // The stick bends the dash while it flies.
      if (mag > 0) {
        const k = Math.min(1, TUNING.dash.steerPerS * dt);
        let dx = a.dashX[i] + (mx / mag - a.dashX[i]) * k;
        let dy = a.dashY[i] + (my / mag - a.dashY[i]) * k;
        const len = Math.sqrt(dx * dx + dy * dy);
        if (len > 0.001) {
          dx /= len;
          dy /= len;
          a.dashX[i] = dx;
          a.dashY[i] = dy;
        }
      }
      a.vx[i] = a.dashX[i] * DASH_SPEED;
      a.vy[i] = a.dashY[i] * DASH_SPEED;
      return;
    case Action.Stagger:
      steer(a, i, 0, 0, dt, false);
      return;
    case Action.Guard:
      speed *= TUNING.guard.moveScale;
      steer(a, i, mx * speed, my * speed, dt, mag > 0);
      return;
    case Action.Cast:
      speed *= TUNING.cast.moveScale;
      steer(a, i, mx * speed, my * speed, dt, mag > 0);
      return;
    case Action.Attack:
      speed *= world.playerWeapon[slot].combo[a.comboStep[i]].moveScale;
      // Lunge momentum bleeds off with friction rather than snapping to the slow attack pace.
      steer(a, i, mx * speed, my * speed, dt, mag > 0 && speed > 0);
      return;
    default:
      steer(a, i, mx * speed, my * speed, dt, mag > 0);
  }
}

/** Pushes overlapping actors apart; planted dummies only push the other actor. */
/** Dummies, barrels and the boss do not get shoved around by bodies. */
function planted(a: ActorStore, i: number): boolean {
  const k = a.kind[i];
  return (
    k === ActorKind.Dummy ||
    k === ActorKind.Barrel ||
    (k === ActorKind.Enemy && a.species[i] === Species.Cinderhulk)
  );
}

/** Pushes actor i out of every solid block it overlaps (SPEC §4.4: circles against boxes). */
function collideBlocks(world: World, a: ActorStore, i: number): void {
  const r = a.radius[i];
  for (const b of world.arena.blocks) {
    const nx = Math.max(b.x, Math.min(a.x[i], b.x + b.w));
    const ny = Math.max(b.y, Math.min(a.y[i], b.y + b.h));
    const dx = a.x[i] - nx;
    const dy = a.y[i] - ny;
    const d2 = dx * dx + dy * dy;
    if (d2 >= r * r) continue;
    const d = Math.sqrt(d2);
    if (d === 0) {
      // Centre inside the block: leave by the nearest side.
      const left = a.x[i] - b.x;
      const right = b.x + b.w - a.x[i];
      const top = a.y[i] - b.y;
      const bottom = b.y + b.h - a.y[i];
      const m = Math.min(left, right, top, bottom);
      a.x[i] = m === left ? b.x - r : m === right ? b.x + b.w + r : a.x[i];
      a.y[i] = m === top ? b.y - r : m === bottom ? b.y + b.h + r : a.y[i];
      continue;
    }
    const ux = dx / d;
    const uy = dy / d;
    a.x[i] = nx + ux * r;
    a.y[i] = ny + uy * r;
    // Lose the speed going into the block.
    const into = a.vx[i] * ux + a.vy[i] * uy;
    if (into < 0) {
      a.vx[i] -= into * ux;
      a.vy[i] -= into * uy;
    }
    const kinto = a.kvx[i] * ux + a.kvy[i] * uy;
    if (kinto < 0 && !wallBang(world, i, a.x[i], a.y[i], 0, 0)) {
      a.kvx[i] -= kinto * ux;
      a.kvy[i] -= kinto * uy;
    }
  }
}

function separate(a: ActorStore): void {
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1) continue;
    for (let j = i + 1; j < a.highWater; j++) {
      if (a.alive[j] !== 1) continue;
      const dx = a.x[j] - a.x[i];
      const dy = a.y[j] - a.y[i];
      const r = a.radius[i] + a.radius[j];
      const d2 = dx * dx + dy * dy;
      if (d2 >= r * r) continue;
      const d = Math.sqrt(d2);
      const nx = d > 0 ? dx / d : 1;
      const ny = d > 0 ? dy / d : 0;
      const overlap = r - d;
      const iPlanted = planted(a, i);
      const jPlanted = planted(a, j);
      const shareI = iPlanted && !jPlanted ? 0 : jPlanted && !iPlanted ? 1 : 0.5;
      a.x[i] -= nx * overlap * shareI;
      a.y[i] -= ny * overlap * shareI;
      a.x[j] += nx * overlap * (1 - shareI);
      a.y[j] += ny * overlap * (1 - shareI);
    }
  }
}

/** Applies one tick of movement to every actor. */
export function stepMovement(
  world: World,
  inputs: readonly (InputFrame | undefined)[],
  dt: number,
): void {
  const a = world.actors;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const i = world.playerActor[slot];
    if (i < 0 || a.alive[i] !== 1 || a.freeze[i] > 0) continue;
    playerInputTarget(world, slot, i, inputs[slot], dt);
  }

  const width = world.arena.width;
  const height = world.arena.height;
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1 || a.freeze[i] > 0) continue;
    if (a.kind[i] === ActorKind.Dummy) {
      // Drift back to the post once left alone for a moment.
      const hx = a.homeX[i] - a.x[i];
      const hy = a.homeY[i] - a.y[i];
      const away = Math.sqrt(hx * hx + hy * hy);
      if (a.sinceHit[i] > DUMMY_RETURN_TICKS && away > 1) {
        const speed = Math.min(TUNING.dummy.homeSpeed, away * 4);
        a.vx[i] = (hx / away) * speed;
        a.vy[i] = (hy / away) * speed;
      } else {
        a.vx[i] = 0;
        a.vy[i] = 0;
      }
    }
    decayKnockback(a, i, dt);
    const r = a.radius[i];
    let x = a.x[i] + (a.vx[i] + a.kvx[i]) * dt;
    let y = a.y[i] + (a.vy[i] + a.kvy[i]) * dt;
    if (x < r || x > width - r) {
      x = x < r ? r : width - r;
      a.vx[i] = 0;
      if (!wallBang(world, i, x, y, -1, 0)) a.kvx[i] = 0;
    }
    if (y < r || y > height - r) {
      y = y < r ? r : height - r;
      a.vy[i] = 0;
      if (!wallBang(world, i, x, y, 0, -1)) a.kvy[i] = 0;
    }
    a.x[i] = x;
    a.y[i] = y;
  }
  separate(a);
  if (world.arena.blocks.length > 0) {
    for (let i = 0; i < a.highWater; i++) if (a.alive[i] === 1) collideBlocks(world, a, i);
  }
}
