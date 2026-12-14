/**
 * The simulation world: everything that decides the outcome of a match, and nothing else.
 * Pure TypeScript: runs in a browser, in Node tests and (later) on the online host.
 */

import { ACTOR_CAPACITY, MAX_PLAYERS } from '../config/constants';
import type { ArenaDef, SpawnPoint } from '../content/arenas';
import { TUNING } from '../content/tuning';
import { RUNEBLADE, type WeaponDef } from '../content/weapons';
import { Rng } from '../core/rng';
import { ActorKind, ActorStore, TEAM_NEUTRAL } from './actors';
import { SpatialHash } from './collision';
import { SimEventQueue } from './events';

/** An action pressed slightly early, kept for the input buffer window (SPEC §4.4). */
export const Buffered = {
  None: 0,
  Attack: 1,
  Dash: 2,
} as const;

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
  /** Weapon of each player slot. */
  readonly playerWeapon: WeaponDef[];
  /** Buttons held on the previous tick per slot, to detect presses. */
  readonly prevButtons: Uint16Array;
  /** Buffered action per slot (Buffered) and the tick after which it expires. */
  readonly buffered: Uint8Array;
  readonly bufferExpires: Int32Array;
  /** Ticks of whole-game hit-stop left (single player only, SPEC §4.4). */
  hitStop = 0;
  /** What happened during the last tick, for presentation. */
  readonly events = new SimEventQueue(128);
  readonly grid: SpatialHash;

  constructor(options: WorldOptions) {
    this.seed = options.seed;
    this.rng = new Rng(options.seed);
    this.arena = options.arena;
    this.actors = new ActorStore(ACTOR_CAPACITY);
    this.playerActor = new Int16Array(MAX_PLAYERS).fill(-1);
    this.playerWeapon = Array.from({ length: MAX_PLAYERS }, () => RUNEBLADE);
    this.prevButtons = new Uint16Array(MAX_PLAYERS);
    this.buffered = new Uint8Array(MAX_PLAYERS);
    this.bufferExpires = new Int32Array(MAX_PLAYERS);
    const margin = options.arena.wall;
    this.grid = new SpatialHash(
      -margin,
      -margin,
      options.arena.width + margin,
      options.arena.height + margin,
      ACTOR_CAPACITY,
    );
  }

  /** Number of player slots with a fighter. Two or more make hit-stop local (SPEC §4.4). */
  playerCount(): number {
    let n = 0;
    for (const index of this.playerActor) if (index >= 0) n++;
    return n;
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
  const index = world.actors.spawn(ActorKind.Fighter, slot, px, py, {
    radius: TUNING.fighter.radius,
    hp: TUNING.fighter.baseHp,
    poise: TUNING.poise.max,
  });
  if (index >= 0) world.playerActor[slot] = index;
  return index;
}

/** Spawns a training dummy planted at (x, y). */
export function spawnDummy(world: World, x: number, y: number): number {
  const d = TUNING.dummy;
  return world.actors.spawn(ActorKind.Dummy, TEAM_NEUTRAL, x, y, {
    radius: d.radius,
    hp: d.hp,
    poise: d.poise,
  });
}
