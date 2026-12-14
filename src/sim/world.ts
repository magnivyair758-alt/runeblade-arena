/**
 * The simulation world: everything that decides the outcome of a match, and nothing else.
 * Pure TypeScript: runs in a browser, in Node tests and (later) on the online host.
 */

import { ACTOR_CAPACITY, MAX_PLAYERS } from '../config/constants';
import type { ArenaDef, SpawnPoint } from '../content/arenas';
import { TUNING } from '../content/tuning';
import { Rng } from '../core/rng';
import { ActorKind, ActorStore } from './actors';

export interface WorldOptions {
  readonly seed: number;
  readonly arena: ArenaDef;
}

export class World {
  /** Ticks simulated so far. */
  tick = 0;
  readonly seed: number;
  readonly rng: Rng;
  readonly arena: ArenaDef;
  readonly actors: ActorStore;
  /** Player slot to actor index, -1 when the slot is empty. */
  readonly playerActor: Int16Array;

  constructor(options: WorldOptions) {
    this.seed = options.seed;
    this.rng = new Rng(options.seed);
    this.arena = options.arena;
    this.actors = new ActorStore(ACTOR_CAPACITY);
    this.playerActor = new Int16Array(MAX_PLAYERS).fill(-1);
  }
}

/**
 * Spawns the fighter of a player slot at that slot's spawn point, or at (x, y) when given.
 * Returns the actor index, or -1 when the slot is invalid or the store is full.
 */
export function spawnPlayerFighter(world: World, slot: number, x?: number, y?: number): number {
  if (slot < 0 || slot >= world.playerActor.length) return -1;
  const spawns = world.arena.spawns;
  const spawn: SpawnPoint | undefined =
    spawns.length > 0 ? spawns[Math.min(slot, spawns.length - 1)] : undefined;
  const px = x ?? (spawn ? spawn.x : world.arena.width / 2);
  const py = y ?? (spawn ? spawn.y : world.arena.height / 2);
  const index = world.actors.spawn(ActorKind.Fighter, slot, px, py, TUNING.fighter.radius);
  if (index >= 0) world.playerActor[slot] = index;
  return index;
}
