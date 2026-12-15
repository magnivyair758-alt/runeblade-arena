/**
 * Ground zones each tick (SPEC §4.5, §4.6): fire from this tick lights oil (Ignition blast) and
 * grass (Wildfire, which spreads patch to patch); actors standing in oil become Oiled, in burning
 * grass Burning; steam clouds fade; Training grows used props back.
 */

import { REACTION, Reaction } from '../../content/statuses';
import { secondsToTicks, TICK_S, TUNING } from '../../content/tuning';
import { SimEventType, Status } from '../events';
import type { World } from '../world';
import { CINDERHULK, HEXER, Species } from '../../content/enemies';
import { Element } from '../../content/elements';
import { atan2Angle } from '../../core/dmath';
import { ActorKind, TEAM_ENEMY } from '../actors';
import { MarkKind, ZoneKind, ZoneState } from '../zones';
import { dealArea, dealHit, HitKind, ignitionBlast, makeSpec } from './damage';
import { applyElementStatus, TICKS } from './reactions';

const LAVA_LIFE = secondsToTicks(CINDERHULK.lava.lifeS);
const spec = makeSpec();

function enemySpec(damage: number, knockback: number, heavy: boolean): typeof spec {
  spec.damage = damage;
  spec.element = Element.Fire;
  spec.knockback = knockback;
  spec.poise = heavy ? 20 : 8;
  spec.heavy = heavy;
  spec.stop = 0;
  spec.stacks = 0;
  spec.flags = 0;
  spec.kind = HitKind.Other;
  return spec;
}

/** A marked spot runs out: it bursts (curses, meteors) or becomes a lava pool. */
function burstMark(world: World, z: number): void {
  const zs = world.zones;
  const x = zs.x[z];
  const y = zs.y[z];
  const r = zs.radius[z];
  if (zs.variant[z] === MarkKind.LavaPool) {
    zs.kind[z] = ZoneKind.Lava;
    zs.life[z] = LAVA_LIFE;
    zs.timer[z] = 0;
    return;
  }
  const meteor = zs.variant[z] === MarkKind.Meteor;
  zs.alive[z] = 0;
  const e = world.events.push(SimEventType.Explosion, world.tick, -1);
  e.x = x;
  e.y = y;
  e.amount = r;
  e.element = Element.Fire;
  e.flags = meteor ? 1 : 0;
  const s = meteor
    ? enemySpec(CINDERHULK.meteors.damage, 420, true)
    : enemySpec(HEXER.damage, 200, false);
  dealArea(world, -1, x, y, r, s, 0, -1, TEAM_ENEMY);
}

/** A shockwave ring grows; whoever stands on its edge is struck once. */
function rollRing(world: World, z: number): void {
  const zs = world.zones;
  const a = world.actors;
  const ring = CINDERHULK.slam;
  zs.radius[z] += ring.ringSpeed * TICK_S;
  if (zs.radius[z] >= ring.ringMax) {
    zs.alive[z] = 0;
    return;
  }
  const r = zs.radius[z];
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1 || a.team[i] === TEAM_ENEMY || a.kind[i] === ActorKind.Dummy) continue;
    const dx = a.x[i] - zs.x[z];
    const dy = a.y[i] - zs.y[z];
    const d = Math.sqrt(dx * dx + dy * dy);
    if (Math.abs(d - r) > ring.ringWidth + a.radius[i] || !zs.markHit(z, i)) continue;
    dealHit(world, -1, i, enemySpec(ring.ringDamage, 380, false), atan2Angle(dy, dx), 0);
  }
}

const SPREAD_TICKS = secondsToTicks(REACTION.wildfire.spreadS);
const BURN_TICKS = secondsToTicks(REACTION.wildfire.burnS);
const REGROW_TICKS = secondsToTicks(TUNING.training.propRegrowS);
/** Patches closer than this (edge to edge) catch fire from each other. */
const SPREAD_GAP = 14;

function overlaps(world: World, z: number, x: number, y: number, r: number): boolean {
  const zs = world.zones;
  const dx = zs.x[z] - x;
  const dy = zs.y[z] - y;
  const reach = zs.radius[z] + r;
  return dx * dx + dy * dy <= reach * reach;
}

function reaction(world: World, source: number, id: number, x: number, y: number): void {
  const e = world.events.push(SimEventType.Reaction, world.tick, source);
  e.x = x;
  e.y = y;
  e.amount = id;
}

/** Lights oil and grass touched by fire this tick; blasts may touch more, so the queue grows. */
function burnTouches(world: World): void {
  const q = world.fireTouches;
  const zs = world.zones;
  for (let k = 0; k < q.count; k++) {
    for (let z = 0; z < zs.highWater; z++) {
      if (zs.alive[z] !== 1 || zs.state[z] !== ZoneState.Ready) continue;
      if (!overlaps(world, z, q.x[k], q.y[k], q.r[k])) continue;
      if (zs.kind[z] === ZoneKind.Oil) {
        zs.setState(z, ZoneState.Spent, q.source[k]);
        reaction(world, q.source[k], Reaction.Ignition, zs.x[z], zs.y[z]);
        ignitionBlast(
          world,
          q.source[k],
          zs.x[z],
          zs.y[z],
          REACTION.ignition.radius + zs.radius[z] * 0.4,
          1,
        );
      } else if (zs.kind[z] === ZoneKind.Grass) {
        zs.setState(z, ZoneState.Burning, q.source[k]);
        reaction(world, q.source[k], Reaction.Wildfire, zs.x[z], zs.y[z]);
      }
    }
  }
  q.count = 0;
}

function ageZones(world: World): void {
  const zs = world.zones;
  for (let z = 0; z < zs.highWater; z++) {
    if (zs.alive[z] !== 1) continue;
    if (zs.timer[z] < 0xffff) zs.timer[z]++;
    if (zs.kind[z] === ZoneKind.Ring) {
      rollRing(world, z);
      continue;
    }
    if (zs.life[z] > 0) {
      // Timed zones: steam, marks, lava pools, frost.
      if (zs.life[z] <= 1) {
        if (zs.kind[z] === ZoneKind.Mark) burstMark(world, z);
        else zs.alive[z] = 0;
      } else {
        zs.life[z]--;
      }
      if (zs.kind[z] !== ZoneKind.Grass && zs.kind[z] !== ZoneKind.Oil) continue;
    }
    if (zs.state[z] === ZoneState.Burning) {
      if (zs.timer[z] === SPREAD_TICKS) {
        for (let o = 0; o < zs.highWater; o++) {
          if (o === z || zs.alive[o] !== 1 || zs.kind[o] !== ZoneKind.Grass) continue;
          if (
            zs.state[o] !== ZoneState.Ready ||
            !overlaps(world, o, zs.x[z], zs.y[z], zs.radius[z] + SPREAD_GAP)
          )
            continue;
          zs.setState(o, ZoneState.Burning, zs.source[z]);
        }
      }
      if (zs.timer[z] >= BURN_TICKS) zs.setState(z, ZoneState.Spent, zs.source[z]);
    } else if (zs.state[z] === ZoneState.Spent && world.training && zs.timer[z] >= REGROW_TICKS) {
      zs.setState(z, ZoneState.Ready, -1);
    }
  }
}

function status(world: World, target: number, id: number): void {
  const e = world.events.push(SimEventType.Status, world.tick, -1);
  e.target = target;
  e.amount = id;
  e.x = world.actors.x[target];
  e.y = world.actors.y[target];
}

/** Statuses from the ground under each actor. */
function standIn(world: World): void {
  const a = world.actors;
  const zs = world.zones;
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1) continue;
    for (let z = 0; z < zs.highWater; z++) {
      if (zs.alive[z] !== 1 || !overlaps(world, z, a.x[i], a.y[i], a.radius[i] * 0.5)) continue;
      if (zs.kind[z] === ZoneKind.Oil && zs.state[z] === ZoneState.Ready) {
        if (a.oiled[i] === 0) status(world, i, Status.Oiled);
        a.oiled[i] = TICKS.oiled;
      } else if (
        ((zs.kind[z] === ZoneKind.Grass && zs.state[z] === ZoneState.Burning) ||
          zs.kind[z] === ZoneKind.Lava) &&
        a.wet[i] === 0 &&
        a.species[i] !== Species.Cinderhulk &&
        a.kind[i] !== ActorKind.Barrel
      ) {
        if (a.burning[i] === 0) status(world, i, Status.Burning);
        // Lava burns for half as long: walking out of it is the lesson, not a death sentence.
        a.burning[i] =
          zs.kind[z] === ZoneKind.Lava ? Math.max(a.burning[i], TICKS.burning >> 1) : TICKS.burning;
        a.burnSource[i] = zs.kind[z] === ZoneKind.Lava ? -1 : zs.source[z];
      } else if (
        zs.kind[z] === ZoneKind.Frost &&
        a.kind[i] === ActorKind.Enemy &&
        (world.tick + z) % 30 === 0
      ) {
        // Frost left by a dash chills enemies who stand in it.
        if (applyElementStatus(a, i, zs.source[z], Element.Frost, 1, 0) === 3)
          status(world, i, Status.Frozen);
      }
    }
  }
}

export function stepZones(world: World): void {
  burnTouches(world);
  ageZones(world);
  standIn(world);
}

/** The steam cloud an actor stands in, or -1. */
export function steamAt(world: World, x: number, y: number): number {
  const zs = world.zones;
  for (let z = 0; z < zs.highWater; z++) {
    if (zs.alive[z] === 1 && zs.kind[z] === ZoneKind.Steam && overlaps(world, z, x, y, 0)) return z;
  }
  return -1;
}
