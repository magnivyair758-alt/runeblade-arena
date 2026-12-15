/**
 * Enemy brains (SPEC §6.3, §6.5): state machines plus steering. Shared parts here (targets,
 * attack tokens, steering, path following) and the melee species: Husk (telegraphed lunge),
 * Bulwark (slow-turning shield, bash) and Sparkling (swarm, fuse, burst). Ranged species are in
 * aiRanged.ts, the Cinderhulk in boss.ts.
 */

import { ACTOR_CAPACITY } from '../../config/constants';
import { ATTACK_TOKENS, BULWARK, HUSK, Species, SPARKLING } from '../../content/enemies';
import { STATUS } from '../../content/statuses';
import { secondsToTicks, TICK_S } from '../../content/tuning';
import { atan2Angle, cos16, degreesToAngle, length2, sin16 } from '../../core/dmath';
import { ActorKind } from '../actors';
import { AiState } from '../aiState';
import { SimEventType } from '../events';
import type { World } from '../world';
import { stepHexer, stepSlinger } from './aiRanged';
import { stepSparkling } from './aiSwarm';
import { stepBoss } from './boss';
import { dealHit, HIT_STOP, HitKind, makeSpec } from './damage';

const ACCEL = 1500;
const FLOW_EVERY = 12;
const PATH_EVERY = 30;
const RETARGET_EVERY = 30;
/** Enemies waiting for a token keep this far from their target. */
const WAIT_RING = 210;
/** Bulwarks turn slowly, so flanking works: radians per second. */
const BULWARK_TURN = Math.round(((2.6 / (Math.PI * 2)) * 65536) / 60);
const BASH_CONE = degreesToAngle(60);

export const T = {
  huskWindup: secondsToTicks(HUSK.telegraphS),
  huskLunge: secondsToTicks(HUSK.lungeS),
  huskRecover: secondsToTicks(HUSK.recoveryS),
  huskCooldown: secondsToTicks(HUSK.cooldownS),
  bashWindup: secondsToTicks(BULWARK.telegraphS),
  bashRecover: secondsToTicks(BULWARK.recoveryS),
  bashCooldown: secondsToTicks(BULWARK.cooldownS),
  fuse: secondsToTicks(SPARKLING.fuseS),
} as const;

const spec = makeSpec();
const flowX = new Float64Array(8);
const flowY = new Float64Array(8);
const point = { x: 0, y: 0 };
const candidates = new Int32Array(ACTOR_CAPACITY);

/** Distance from enemy i to its target fighter, or Infinity without one. */
export function targetDistance(world: World, i: number): number {
  const slot = world.actors.aiTarget[i];
  if (slot < 0) return Infinity;
  const t = world.playerActor[slot];
  const a = world.actors;
  return length2(a.x[t] - a.x[i], a.y[t] - a.y[i]);
}

/** Actor index of enemy i's target fighter (call after pickTarget; -1 without one). */
export function targetActor(world: World, i: number): number {
  const slot = world.actors.aiTarget[i];
  return slot < 0 ? -1 : world.playerActor[slot];
}

function standing(world: World, slot: number): boolean {
  const f = world.playerActor[slot];
  return f >= 0 && world.actors.alive[f] === 1 && world.actors.hp[f] > 0;
}

/** Picks the nearest standing fighter now and then, or at once when the target is gone. */
function pickTarget(world: World, i: number): void {
  const a = world.actors;
  const current = a.aiTarget[i];
  if (current >= 0 && standing(world, current) && (world.tick + i) % RETARGET_EVERY !== 0) return;
  let best = -1;
  let bestD = Infinity;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    if (!standing(world, slot)) continue;
    const f = world.playerActor[slot];
    const d = length2(a.x[f] - a.x[i], a.y[f] - a.y[i]);
    if (d < bestD) {
      bestD = d;
      best = slot;
    }
  }
  if (best !== current) a.hasToken[i] = 0;
  a.aiTarget[i] = best;
}

/** True when enemy i would have to wait: it holds no token and its target's are all taken. */
export function tokensFull(world: World, i: number): boolean {
  const a = world.actors;
  const slot = a.aiTarget[i];
  return a.hasToken[i] === 0 && slot >= 0 && world.tokens[slot] >= ATTACK_TOKENS;
}

/** Takes an attack token on the target (SPEC §6.5); true when held. */
export function takeToken(world: World, i: number): boolean {
  const a = world.actors;
  if (a.hasToken[i] === 1) return true;
  const slot = a.aiTarget[i];
  if (slot < 0 || world.tokens[slot] >= ATTACK_TOKENS) return false;
  world.tokens[slot]++;
  a.hasToken[i] = 1;
  return true;
}

export function releaseToken(world: World, i: number): void {
  const a = world.actors;
  if (a.hasToken[i] === 1 && a.aiTarget[i] >= 0 && world.tokens[a.aiTarget[i]] > 0)
    world.tokens[a.aiTarget[i]]--;
  a.hasToken[i] = 0;
}

/** Accelerates enemy i toward velocity (dx, dy) * speed (dx, dy a unit vector or zero). */
export function steer(world: World, i: number, dx: number, dy: number, speed: number): void {
  const a = world.actors;
  let s = speed;
  if (a.chilled[i] > 0) s *= 1 - STATUS.chilled.slow;
  if (a.rooted[i] > 0) s = 0;
  const tx = dx * s;
  const ty = dy * s;
  const ex = tx - a.vx[i];
  const ey = ty - a.vy[i];
  const len = Math.sqrt(ex * ex + ey * ey);
  const max = ACCEL * TICK_S;
  if (len <= max) {
    a.vx[i] = tx;
    a.vy[i] = ty;
  } else {
    a.vx[i] += (ex / len) * max;
    a.vy[i] += (ey / len) * max;
  }
}

export function face(world: World, i: number, x: number, y: number): void {
  const a = world.actors;
  a.aim[i] = atan2Angle(y - a.y[i], x - a.x[i]);
}

/** Walks toward (x, y): straight when the way is clear, else along an A* path (SPEC §6.5). */
export function walkTo(world: World, i: number, x: number, y: number, speed: number): void {
  const a = world.actors;
  let tx = x;
  let ty = y;
  if (!world.nav.lineOfSight(a.x[i], a.y[i], x, y, true)) {
    if (a.pathTimer[i] === 0) {
      a.pathTimer[i] = PATH_EVERY;
      if (world.nav.firstWaypoint(a.x[i], a.y[i], x, y, point)) {
        a.wayX[i] = point.x;
        a.wayY[i] = point.y;
      }
    }
    tx = a.wayX[i];
    ty = a.wayY[i];
  }
  const dx = tx - a.x[i];
  const dy = ty - a.y[i];
  const len = length2(dx, dy);
  if (len < 4) steer(world, i, 0, 0, speed);
  else steer(world, i, dx / len, dy / len, speed);
}

/** Chases the nearest fighter down the flow field; circles at a distance while waiting. */
export function chase(world: World, i: number, speed: number, waiting: boolean): void {
  const a = world.actors;
  const t = targetActor(world, i);
  if (t < 0) {
    steer(world, i, 0, 0, speed);
    return;
  }
  const dx = a.x[t] - a.x[i];
  const dy = a.y[t] - a.y[i];
  const d = length2(dx, dy) || 1;
  if (waiting && d < WAIT_RING) {
    // Circle the target instead of piling in: tangent, with a little push out.
    const side = i % 2 === 0 ? 1 : -1;
    steer(
      world,
      i,
      (-dy / d) * side * 0.8 - (dx / d) * 0.4,
      (dx / d) * side * 0.8 - (dy / d) * 0.4,
      speed * 0.6,
    );
  } else if (world.nav.lineOfSight(a.x[i], a.y[i], a.x[t], a.y[t], true)) {
    steer(world, i, dx / d, dy / d, speed);
  } else if (world.nav.flowDirection(a.x[i], a.y[i], point)) {
    steer(world, i, point.x, point.y, speed);
  } else {
    walkTo(world, i, a.x[t], a.y[t], speed);
  }
  face(world, i, a.x[t], a.y[t]);
}

function setState(world: World, i: number, state: number): void {
  world.actors.aiState[i] = state;
  world.actors.aiTimer[i] = 0;
}

function windupEvent(world: World, i: number): void {
  const a = world.actors;
  const e = world.events.push(SimEventType.Windup, world.tick, i);
  e.amount = a.species[i];
  e.x = a.x[i];
  e.y = a.y[i];
  e.x2 = a.aiX[i];
  e.y2 = a.aiY[i];
}

function attackEvent(world: World, i: number, x: number, y: number): void {
  const e = world.events.push(SimEventType.Attack, world.tick, i);
  e.amount = world.actors.species[i];
  e.x = x;
  e.y = y;
}

function husk(world: World, i: number): void {
  const a = world.actors;
  const t = targetActor(world, i);
  switch (a.aiState[i]) {
    case AiState.Windup:
      steer(world, i, 0, 0, HUSK.speed);
      if (a.aiTimer[i] >= T.huskWindup) {
        setState(world, i, AiState.Strike);
        a.clearHitMask(i);
        attackEvent(world, i, a.x[i], a.y[i]);
      }
      return;
    case AiState.Strike: {
      a.vx[i] = cos16(a.aim[i]) * HUSK.lungeSpeed;
      a.vy[i] = sin16(a.aim[i]) * HUSK.lungeSpeed;
      if (t >= 0 && a.hp[t] > 0) {
        const reach = a.radius[i] + a.radius[t] + HUSK.reach;
        if ((a.x[t] - a.x[i]) ** 2 + (a.y[t] - a.y[i]) ** 2 <= reach * reach && a.markHit(i, t)) {
          fill(HUSK.damage, HUSK.knockback, false);
          dealHit(world, i, t, spec, a.aim[i], 0);
        }
      }
      if (a.aiTimer[i] >= T.huskLunge) setState(world, i, AiState.Recover);
      return;
    }
    case AiState.Recover:
      steer(world, i, 0, 0, HUSK.speed);
      if (a.aiTimer[i] >= T.huskRecover) {
        releaseToken(world, i);
        a.aiCooldown[i] = T.huskCooldown;
        setState(world, i, AiState.Approach);
      }
      return;
    default: {
      const d = targetDistance(world, i);
      const ready = a.aiCooldown[i] === 0 && d <= HUSK.lungeRange && t >= 0;
      if (
        ready &&
        world.nav.lineOfSight(a.x[i], a.y[i], a.x[t], a.y[t], true) &&
        takeToken(world, i)
      ) {
        face(world, i, a.x[t], a.y[t]);
        a.aiX[i] = a.x[i] + cos16(a.aim[i]) * HUSK.lungeSpeed * HUSK.lungeS;
        a.aiY[i] = a.y[i] + sin16(a.aim[i]) * HUSK.lungeSpeed * HUSK.lungeS;
        setState(world, i, AiState.Windup);
        windupEvent(world, i);
        return;
      }
      chase(world, i, HUSK.speed, tokensFull(world, i));
    }
  }
}

function turnToward(world: World, i: number, x: number, y: number, rate: number): void {
  const a = world.actors;
  const want = atan2Angle(y - a.y[i], x - a.x[i]);
  const diff = ((((want - a.aim[i]) & 0xffff) + 32768) & 0xffff) - 32768;
  a.aim[i] = (a.aim[i] + Math.max(-rate, Math.min(rate, diff))) & 0xffff;
}

function bulwark(world: World, i: number): void {
  const a = world.actors;
  const t = targetActor(world, i);
  switch (a.aiState[i]) {
    case AiState.Windup:
      steer(world, i, 0, 0, BULWARK.speed);
      if (a.aiTimer[i] >= T.bashWindup) {
        attackEvent(world, i, a.aiX[i], a.aiY[i]);
        fill(BULWARK.damage, BULWARK.knockback, true);
        // The bash hits whoever stands in the cone ahead.
        for (let slot = 0; slot < world.playerActor.length; slot++) {
          const f = world.playerActor[slot];
          if (f < 0 || a.hp[f] <= 0) continue;
          const dx = a.x[f] - a.x[i];
          const dy = a.y[f] - a.y[i];
          const reach = a.radius[i] + a.radius[f] + BULWARK.reach;
          if (dx * dx + dy * dy > reach * reach) continue;
          const off = Math.abs(
            ((((atan2Angle(dy, dx) - a.aim[i]) & 0xffff) + 32768) & 0xffff) - 32768,
          );
          if (off <= BASH_CONE) dealHit(world, i, f, spec, a.aim[i], 0);
        }
        setState(world, i, AiState.Recover);
      }
      return;
    case AiState.Recover:
      steer(world, i, 0, 0, BULWARK.speed);
      if (a.aiTimer[i] >= T.bashRecover) {
        releaseToken(world, i);
        a.aiCooldown[i] = T.bashCooldown;
        setState(world, i, AiState.Approach);
      }
      return;
    default: {
      if (t < 0) {
        steer(world, i, 0, 0, BULWARK.speed);
        return;
      }
      const d = targetDistance(world, i);
      if (a.aiCooldown[i] === 0 && d <= BULWARK.bashRange && takeToken(world, i)) {
        a.aiX[i] = a.x[i] + cos16(a.aim[i]) * (a.radius[i] + BULWARK.reach);
        a.aiY[i] = a.y[i] + sin16(a.aim[i]) * (a.radius[i] + BULWARK.reach);
        setState(world, i, AiState.Windup);
        windupEvent(world, i);
        return;
      }
      const keep = a.aim[i];
      chase(world, i, BULWARK.speed, tokensFull(world, i));
      // The shield turns slowly toward the target, whatever the feet do.
      a.aim[i] = keep;
      turnToward(world, i, a.x[t], a.y[t], BULWARK_TURN);
    }
  }
}

/** Fills the shared spec for an enemy hit. */
export function fill(damage: number, knockback: number, heavy: boolean): typeof spec {
  spec.damage = damage;
  spec.element = 0;
  spec.knockback = knockback;
  spec.poise = heavy ? 20 : 8;
  spec.heavy = heavy;
  spec.stop = HIT_STOP.light;
  spec.stacks = 0;
  spec.flags = 0;
  spec.kind = HitKind.Other;
  return spec;
}

/** Points the flow field at every standing fighter. */
function buildFlow(world: World): void {
  let n = 0;
  for (let slot = 0; slot < world.playerActor.length && n < flowX.length; slot++) {
    if (!standing(world, slot)) continue;
    const f = world.playerActor[slot];
    flowX[n] = world.actors.x[f];
    flowY[n] = world.actors.y[f];
    n++;
  }
  world.nav.buildFlow(flowX, flowY, n);
}

export function stepAI(world: World): void {
  const a = world.actors;
  // Tokens are recounted from who holds them, so a lost holder never leaks one.
  world.tokens.fill(0);
  for (let i = 0; i < a.highWater; i++) {
    if (
      a.alive[i] === 1 &&
      a.kind[i] === ActorKind.Enemy &&
      a.hasToken[i] === 1 &&
      a.aiTarget[i] >= 0
    ) {
      world.tokens[a.aiTarget[i]]++;
    }
  }
  if (world.tick % FLOW_EVERY === 0) buildFlow(world);
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1 || a.kind[i] !== ActorKind.Enemy || a.freeze[i] > 0) continue;
    if (a.invulnerable[i] > 0) a.invulnerable[i]--;
    if (a.pathTimer[i] > 0) a.pathTimer[i]--;
    if (a.disabled(i)) {
      a.vx[i] = 0;
      a.vy[i] = 0;
      continue;
    }
    if (a.aiTimer[i] < 0xffff) a.aiTimer[i]++;
    if (a.aiState[i] === AiState.Stagger) {
      steer(world, i, 0, 0, 0);
      if (a.aiCooldown[i] > 0) a.aiCooldown[i]--;
      else {
        a.aiCooldown[i] = 20;
        setState(world, i, AiState.Approach);
      }
      continue;
    }
    if (a.aiCooldown[i] > 0) a.aiCooldown[i]--;
    pickTarget(world, i);
    switch (a.species[i]) {
      case Species.Husk:
        husk(world, i);
        break;
      case Species.Bulwark:
        bulwark(world, i);
        break;
      case Species.Sparkling:
        stepSparkling(world, i);
        break;
      case Species.Slinger:
        stepSlinger(world, i);
        break;
      case Species.Hexer:
        stepHexer(world, i);
        break;
      case Species.Cinderhulk:
        stepBoss(world, i);
        break;
      default:
        break;
    }
  }
}

export { candidates, setState, windupEvent, attackEvent };
