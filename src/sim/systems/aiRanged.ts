/**
 * Ranged enemies (SPEC §6.3): the Slinger keeps 300-400 units away and leads its shots; the
 * Hexer curses the ground where a fighter is about to be (a 1 s telegraph) and backs off when
 * approached. Both take attack tokens like everyone else.
 */

import { HEXER, SLINGER } from '../../content/enemies';
import { secondsToTicks, TUNING } from '../../content/tuning';
import { atan2Angle, cos16, length2, sin16 } from '../../core/dmath';
import { TEAM_ENEMY } from '../actors';
import { AiState } from '../aiState';
import type { World } from '../world';
import { MarkKind, ZoneKind } from '../zones';
import {
  attackEvent,
  face,
  releaseToken,
  setState,
  steer,
  takeToken,
  targetActor,
  targetDistance,
  walkTo,
  windupEvent,
} from './ai';

const SLING = {
  windup: secondsToTicks(SLINGER.telegraphS),
  recover: secondsToTicks(SLINGER.recoveryS),
  cooldown: secondsToTicks(SLINGER.cooldownS),
  life: Math.round((SLINGER.range / SLINGER.shotSpeed) * TUNING.simHz),
} as const;

const HEX = {
  windup: secondsToTicks(0.35),
  mark: secondsToTicks(HEXER.telegraphS),
  recover: secondsToTicks(HEXER.recoveryS),
  cooldown: secondsToTicks(HEXER.cooldownS),
} as const;

/** Strafe direction flips every few seconds, per enemy. */
function strafeSign(world: World, i: number): number {
  return ((Math.floor((world.tick + i * 37) / 150) + i) & 1) === 0 ? 1 : -1;
}

/** Holds a ring of [min, max] around the target: back off, close in, or strafe. */
function keepRange(
  world: World,
  i: number,
  t: number,
  min: number,
  max: number,
  speed: number,
  sight: boolean,
): void {
  const a = world.actors;
  const dx = a.x[i] - a.x[t];
  const dy = a.y[i] - a.y[t];
  const d = length2(dx, dy) || 1;
  if (d < min) {
    // Retreat to a point at the middle of the ring, behind us.
    const r = (min + max) / 2;
    walkTo(world, i, a.x[t] + (dx / d) * r, a.y[t] + (dy / d) * r, speed);
  } else if (d > max || !sight) {
    walkTo(world, i, a.x[t], a.y[t], speed);
  } else {
    const s = strafeSign(world, i);
    steer(world, i, (-dy / d) * s, (dx / d) * s, speed * 0.55);
  }
  face(world, i, a.x[t], a.y[t]);
}

/** Where a shot at `speed` from (sx, sy) meets a target moving at (vx, vy) from (px, py). */
function intercept(
  sx: number,
  sy: number,
  px: number,
  py: number,
  vx: number,
  vy: number,
  speed: number,
  out: { x: number; y: number },
): void {
  const dx = px - sx;
  const dy = py - sy;
  const aa = vx * vx + vy * vy - speed * speed;
  const bb = 2 * (dx * vx + dy * vy);
  const cc = dx * dx + dy * dy;
  let time = Math.sqrt(cc) / speed;
  if (Math.abs(aa) > 1e-6) {
    const disc = bb * bb - 4 * aa * cc;
    if (disc >= 0) {
      const root = Math.sqrt(disc);
      const t1 = (-bb - root) / (2 * aa);
      const t2 = (-bb + root) / (2 * aa);
      const best = t1 > 0 && t2 > 0 ? Math.min(t1, t2) : Math.max(t1, t2);
      if (best > 0) time = best;
    }
  }
  // Never lead further than a second ahead: fighters change direction.
  time = Math.min(time, 1);
  out.x = px + vx * time;
  out.y = py + vy * time;
}

const aimPoint = { x: 0, y: 0 };

export function stepSlinger(world: World, i: number): void {
  const a = world.actors;
  const t = targetActor(world, i);
  switch (a.aiState[i]) {
    case AiState.Windup:
      steer(world, i, 0, 0, SLINGER.speed);
      if (t >= 0 && a.aiTimer[i] < SLING.windup * 0.7) {
        // Tracks during most of the wind-up, then commits: the last moment is the dodge window.
        intercept(
          a.x[i],
          a.y[i],
          a.x[t],
          a.y[t],
          a.vx[t] + a.kvx[t],
          a.vy[t] + a.kvy[t],
          SLINGER.shotSpeed,
          aimPoint,
        );
        a.aiX[i] = aimPoint.x;
        a.aiY[i] = aimPoint.y;
        face(world, i, aimPoint.x, aimPoint.y);
      }
      if (a.aiTimer[i] >= SLING.windup) {
        const angle = a.aim[i];
        const offset = a.radius[i] + SLINGER.shotRadius + 4;
        world.projectiles.spawn({
          kind: 0,
          owner: i,
          team: TEAM_ENEMY,
          element: 0,
          x: a.x[i] + cos16(angle) * offset,
          y: a.y[i] + sin16(angle) * offset,
          vx: cos16(angle) * SLINGER.shotSpeed,
          vy: sin16(angle) * SLINGER.shotSpeed,
          radius: SLINGER.shotRadius,
          life: SLING.life,
          damage: SLINGER.damage,
          knockback: SLINGER.knockback,
          explodeRadius: 0,
          stacks: 0,
          halfWidth: 0,
          flags: 0,
        });
        attackEvent(world, i, a.x[i], a.y[i]);
        setState(world, i, AiState.Recover);
      }
      return;
    case AiState.Recover:
      steer(world, i, 0, 0, SLINGER.speed);
      if (a.aiTimer[i] >= SLING.recover) {
        releaseToken(world, i);
        a.aiCooldown[i] = SLING.cooldown;
        setState(world, i, AiState.Approach);
      }
      return;
    default: {
      if (t < 0) {
        steer(world, i, 0, 0, SLINGER.speed);
        return;
      }
      const sight = world.nav.lineOfSight(a.x[i], a.y[i], a.x[t], a.y[t]);
      const d = targetDistance(world, i);
      if (
        a.aiCooldown[i] === 0 &&
        sight &&
        d <= SLINGER.range * 0.8 &&
        d >= SLINGER.keepMin * 0.6 &&
        takeToken(world, i)
      ) {
        a.aiX[i] = a.x[t];
        a.aiY[i] = a.y[t];
        setState(world, i, AiState.Windup);
        windupEvent(world, i);
        return;
      }
      keepRange(world, i, t, SLINGER.keepMin, SLINGER.keepMax, SLINGER.speed, sight);
    }
  }
}

export function stepHexer(world: World, i: number): void {
  const a = world.actors;
  const t = targetActor(world, i);
  switch (a.aiState[i]) {
    case AiState.Windup:
      steer(world, i, 0, 0, HEXER.speed);
      if (a.aiTimer[i] >= HEX.windup) {
        const z = world.zones.spawn(
          ZoneKind.Mark,
          a.aiX[i],
          a.aiY[i],
          HEXER.aoeRadius,
          HEX.mark,
          i,
        );
        if (z >= 0) world.zones.variant[z] = MarkKind.Hex;
        attackEvent(world, i, a.aiX[i], a.aiY[i]);
        setState(world, i, AiState.Recover);
      }
      return;
    case AiState.Recover:
      if (t >= 0) keepRange(world, i, t, HEXER.keepMin, HEXER.keepMax, HEXER.speed, true);
      if (a.aiTimer[i] >= HEX.recover) {
        releaseToken(world, i);
        a.aiCooldown[i] = HEX.cooldown;
        setState(world, i, AiState.Approach);
      }
      return;
    default: {
      if (t < 0) {
        steer(world, i, 0, 0, HEXER.speed);
        return;
      }
      const d = targetDistance(world, i);
      if (d < HEXER.fleeRange) {
        // Too close: run, and do not cast.
        keepRange(world, i, t, HEXER.keepMin, HEXER.keepMax, HEXER.speed * 1.15, true);
        return;
      }
      if (a.aiCooldown[i] === 0 && d <= HEXER.range && takeToken(world, i)) {
        // Curse where the fighter is heading.
        const vx = a.vx[t] + a.kvx[t];
        const vy = a.vy[t] + a.kvy[t];
        a.aiX[i] = Math.max(40, Math.min(world.arena.width - 40, a.x[t] + vx * HEXER.leadS));
        a.aiY[i] = Math.max(40, Math.min(world.arena.height - 40, a.y[t] + vy * HEXER.leadS));
        a.aim[i] = atan2Angle(a.aiY[i] - a.y[i], a.aiX[i] - a.x[i]);
        setState(world, i, AiState.Windup);
        windupEvent(world, i);
        return;
      }
      keepRange(world, i, t, HEXER.keepMin, HEXER.keepMax, HEXER.speed, true);
    }
  }
}
