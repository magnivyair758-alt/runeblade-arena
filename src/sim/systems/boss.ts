/**
 * The Cinderhulk (SPEC §6.4): slams that send out shockwave rings, lava pools from phase 2,
 * meteor rain in phase 3. Every telegraph lasts 0.9-1.1 s; every third slam the forge vents and
 * the boss takes extra damage (a stagger window); a roar marks each phase change.
 */

import { CINDERHULK } from '../../content/enemies';
import { secondsToTicks } from '../../content/tuning';
import { cos16, sin16 } from '../../core/dmath';
import { TEAM_ENEMY } from '../actors';
import { AiState } from '../aiState';
import { SimEventType } from '../events';
import type { World } from '../world';
import { MarkKind, ZoneKind } from '../zones';
import {
  attackEvent,
  face,
  fill,
  setState,
  steer,
  targetActor,
  targetDistance,
  walkTo,
  windupEvent,
} from './ai';
import { dealArea } from './damage';

const C = CINDERHULK;
const TICKS = {
  emerge: secondsToTicks(1.6),
  slam: secondsToTicks(C.slam.telegraphS),
  slamRecover: secondsToTicks(C.slam.recoveryS),
  rest: C.restS.map(secondsToTicks),
  vent: secondsToTicks(C.ventS),
  roar: secondsToTicks(C.roarS),
  lavaCast: secondsToTicks(0.8),
  lavaMark: secondsToTicks(C.lava.telegraphS),
  meteorEvery: secondsToTicks(C.meteors.everyS),
  meteorMark: secondsToTicks(C.meteors.telegraphS),
} as const;

/** What a Channel is doing, kept in castSpell (unused by enemies otherwise). */
const Channel = { Lava: 1, Meteors: 2 } as const;

function mark(
  world: World,
  i: number,
  kind: number,
  x: number,
  y: number,
  radius: number,
  ticks: number,
): void {
  const w = world.arena;
  const z = world.zones.spawn(
    ZoneKind.Mark,
    Math.max(60, Math.min(w.width - 60, x)),
    Math.max(60, Math.min(w.height - 60, y)),
    radius,
    ticks,
    i,
  );
  if (z >= 0) world.zones.variant[z] = kind;
}

/** A point near a random standing fighter, scattered by up to `scatter`. */
function nearFighter(world: World, scatter: number, out: { x: number; y: number }): boolean {
  const a = world.actors;
  let count = 0;
  for (const f of world.playerActor) if (f >= 0 && a.hp[f] > 0) count++;
  if (count === 0) return false;
  let pick = world.rng.int(count);
  for (const f of world.playerActor) {
    if (f < 0 || a.hp[f] <= 0) continue;
    if (pick-- > 0) continue;
    const angle = world.rng.int(65536);
    const r = Math.sqrt(world.rng.float()) * scatter;
    out.x = a.x[f] + cos16(angle) * r;
    out.y = a.y[f] + sin16(angle) * r;
    return true;
  }
  return false;
}

const spot = { x: 0, y: 0 };

/** Next attack: slams close up; lava from phase 2; meteors every third choice in phase 3. */
function choose(world: World, i: number): void {
  const a = world.actors;
  const phase = a.aiPhase[i];
  const t = targetActor(world, i);
  const d = targetDistance(world, i);
  a.aiCount[i]++;
  if (phase >= 2 && a.aiCount[i] % 3 === 0) {
    a.castSpell[i] = Channel.Meteors;
    setState(world, i, AiState.Channel);
    windupEvent(world, i);
    return;
  }
  if (phase >= 1 && (d > 340 || a.aiCount[i] % 4 === 0)) {
    a.castSpell[i] = Channel.Lava;
    setState(world, i, AiState.Channel);
    windupEvent(world, i);
    return;
  }
  if (t >= 0) face(world, i, a.x[t], a.y[t]);
  a.aiX[i] = a.x[i] + cos16(a.aim[i]) * (a.radius[i] + C.slam.ahead);
  a.aiY[i] = a.y[i] + sin16(a.aim[i]) * (a.radius[i] + C.slam.ahead);
  setState(world, i, AiState.Windup);
  windupEvent(world, i);
}

function slam(world: World, i: number): void {
  const a = world.actors;
  attackEvent(world, i, a.aiX[i], a.aiY[i]);
  dealArea(
    world,
    i,
    a.aiX[i],
    a.aiY[i],
    C.slam.radius,
    fill(C.slam.damage, C.slam.knockback, true),
    0,
    -1,
    TEAM_ENEMY,
  );
  // The shockwave ring rolls out from the impact.
  const z = world.zones.spawn(ZoneKind.Ring, a.aiX[i], a.aiY[i], C.slam.radius * 0.6, 0, i);
  if (z >= 0) world.zones.variant[z] = 0;
}

/** Phase changes at 66% and 33% health: a roar that throws fighters back. */
function checkPhase(world: World, i: number): boolean {
  const a = world.actors;
  const phase = a.aiPhase[i];
  if (phase >= C.phases.length || a.hp[i] > a.maxHp[i] * C.phases[phase]) return false;
  a.aiPhase[i] = phase + 1;
  a.invulnerable[i] = TICKS.roar;
  a.aiCount[i] = 0;
  setState(world, i, AiState.Roar);
  const e = world.events.push(SimEventType.BossPhase, world.tick, i);
  e.amount = phase + 1;
  e.x = a.x[i];
  e.y = a.y[i];
  dealArea(
    world,
    i,
    a.x[i],
    a.y[i],
    C.roarRadius,
    fill(5, C.roarKnockback, false),
    0,
    -1,
    TEAM_ENEMY,
  );
  return true;
}

export function stepBoss(world: World, i: number): void {
  const a = world.actors;
  const t = targetActor(world, i);
  const state = a.aiState[i];
  if (state !== AiState.Emerge && state !== AiState.Roar && checkPhase(world, i)) return;
  switch (state) {
    case AiState.Emerge:
      steer(world, i, 0, 0, C.speed);
      a.invulnerable[i] = Math.max(a.invulnerable[i], 2);
      if (a.aiTimer[i] >= TICKS.emerge) {
        a.aiCooldown[i] = TICKS.rest[0];
        setState(world, i, AiState.Approach);
      }
      return;
    case AiState.Roar:
      steer(world, i, 0, 0, C.speed);
      if (a.aiTimer[i] >= TICKS.roar) {
        a.aiCooldown[i] = TICKS.rest[a.aiPhase[i]];
        setState(world, i, AiState.Approach);
      }
      return;
    case AiState.Windup:
      steer(world, i, 0, 0, C.speed);
      if (a.aiTimer[i] >= TICKS.slam) {
        slam(world, i);
        setState(world, i, AiState.Recover);
      }
      return;
    case AiState.Recover:
      steer(world, i, 0, 0, C.speed);
      if (a.aiTimer[i] >= TICKS.slamRecover) {
        a.aiCooldown[i] = TICKS.rest[a.aiPhase[i]];
        // Every few slams the forge in its chest vents: the stagger window (SPEC §6.4).
        const slams = a.aiCount[i];
        if (slams > 0 && slams % C.slamsPerVent === 0) {
          setState(world, i, AiState.Vent);
          const e = world.events.push(SimEventType.BossVent, world.tick, i);
          e.x = a.x[i];
          e.y = a.y[i];
        } else {
          setState(world, i, AiState.Approach);
        }
      }
      return;
    case AiState.Vent:
      steer(world, i, 0, 0, C.speed);
      if (a.aiTimer[i] >= TICKS.vent) setState(world, i, AiState.Approach);
      return;
    case AiState.Channel:
      steer(world, i, 0, 0, C.speed);
      if (a.castSpell[i] === Channel.Lava) {
        if (a.aiTimer[i] === TICKS.lavaCast) {
          for (const f of world.playerActor) {
            if (f >= 0 && a.hp[f] > 0)
              mark(world, i, MarkKind.LavaPool, a.x[f], a.y[f], C.lava.radius, TICKS.lavaMark);
          }
          for (let k = 0; k < C.lava.extra; k++) {
            if (nearFighter(world, 320, spot))
              mark(world, i, MarkKind.LavaPool, spot.x, spot.y, C.lava.radius, TICKS.lavaMark);
          }
          attackEvent(world, i, a.x[i], a.y[i]);
        }
        if (a.aiTimer[i] >= TICKS.lavaCast + 20) {
          a.aiCooldown[i] = TICKS.rest[a.aiPhase[i]];
          setState(world, i, AiState.Approach);
        }
      } else {
        const k = Math.floor(a.aiTimer[i] / TICKS.meteorEvery);
        if (
          a.aiTimer[i] % TICKS.meteorEvery === 0 &&
          k < C.meteors.count &&
          nearFighter(world, C.meteors.scatter, spot)
        ) {
          mark(world, i, MarkKind.Meteor, spot.x, spot.y, C.meteors.radius, TICKS.meteorMark);
        }
        if (k >= C.meteors.count + 2) {
          a.aiCooldown[i] = TICKS.rest[a.aiPhase[i]];
          setState(world, i, AiState.Approach);
        }
      }
      return;
    default:
      if (t < 0) {
        steer(world, i, 0, 0, C.speed);
        return;
      }
      if (a.aiCooldown[i] === 0) {
        choose(world, i);
        return;
      }
      // Lumbers toward the target between attacks.
      if (targetDistance(world, i) > a.radius[i] + 90) walkTo(world, i, a.x[t], a.y[t], C.speed);
      else steer(world, i, 0, 0, C.speed);
      face(world, i, a.x[t], a.y[t]);
  }
}
