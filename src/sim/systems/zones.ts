/**
 * Ground zones each tick (SPEC §4.5, §4.6): fire from this tick lights oil (Ignition blast) and
 * grass (Wildfire, which spreads patch to patch); actors standing in oil become Oiled, in burning
 * grass Burning; steam clouds fade; Training grows used props back.
 */

import { REACTION, Reaction } from '../../content/statuses';
import { secondsToTicks, TUNING } from '../../content/tuning';
import { SimEventType, Status } from '../events';
import type { World } from '../world';
import { ZoneKind, ZoneState } from '../zones';
import { ignitionBlast } from './damage';
import { TICKS } from './reactions';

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
    if (zs.kind[z] === ZoneKind.Steam) {
      if (zs.life[z] <= 1) zs.alive[z] = 0;
      else zs.life[z]--;
      continue;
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
        zs.kind[z] === ZoneKind.Grass &&
        zs.state[z] === ZoneState.Burning &&
        a.wet[i] === 0
      ) {
        if (a.burning[i] === 0) status(world, i, Status.Burning);
        a.burning[i] = TICKS.burning;
        a.burnSource[i] = zs.source[z];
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
