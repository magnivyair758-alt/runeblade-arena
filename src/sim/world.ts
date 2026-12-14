/**
 * The simulation world: everything that decides the outcome of a match, and nothing else.
 * Pure TypeScript: runs in a browser, in Node tests and (later) on the online host.
 */

import { ACTOR_CAPACITY, MAX_PLAYERS } from '../config/constants';
import type { ArenaDef, SpawnPoint } from '../content/arenas';
import { SPELLBLADE, type Loadout } from '../content/loadouts';
import { TUNING } from '../content/tuning';
import type { WeaponDef } from '../content/weapons';
import { Rng } from '../core/rng';
import { ActorKind, ActorStore, TEAM_NEUTRAL } from './actors';
import { SpatialHash } from './collision';
import { SimEventQueue } from './events';
import { ProjectileStore } from './projectiles';
import { ZoneKind, ZoneStore } from './zones';

/** An action pressed slightly early, kept for the input buffer window (SPEC §4.4). */
export const Buffered = {
  None: 0,
  Attack: 1,
  Dash: 2,
  Spell1: 3,
  Spell2: 4,
  Spell3: 5,
  Skill: 6,
  Ultimate: 7,
} as const;

/** Cooldown slots per player: spells 1-3, then the weapon skill. */
export const COOLDOWN_SLOTS = 4;
export const SKILL_COOLDOWN = 3;

export const PROJECTILE_CAPACITY = 160;
export const ZONE_CAPACITY = 48;

export interface WorldOptions {
  readonly seed: number;
  readonly arena: ArenaDef;
  /** Training rules: props grow back, the ultimate charges by itself. */
  readonly training?: boolean;
}

export class World {
  /** Ticks simulated so far. */
  tick = 0;
  readonly seed: number;
  readonly rng: Rng;
  readonly arena: ArenaDef;
  readonly training: boolean;
  readonly actors: ActorStore;
  readonly projectiles = new ProjectileStore(PROJECTILE_CAPACITY);
  readonly zones = new ZoneStore(ZONE_CAPACITY);
  /** Player slot to actor index, -1 when the slot is empty. */
  readonly playerActor: Int16Array;
  /** Loadout of each player slot. */
  readonly playerLoadout: Loadout[];
  /** Weapon of each player slot (the loadout's weapon). */
  readonly playerWeapon: WeaponDef[];
  /** Buttons held on the previous tick per slot, to detect presses. */
  readonly prevButtons: Uint16Array;
  /** Buffered action per slot (Buffered) and the tick after which it expires. */
  readonly buffered: Uint8Array;
  readonly bufferExpires: Int32Array;
  /** Cooldown ticks left: COOLDOWN_SLOTS per player slot. */
  readonly cooldowns: Uint16Array;
  /** Ultimate meter per slot, 0..TUNING.ultimate.max. */
  readonly ultimate: Float64Array;
  /** Blade Tempest ticks left per slot. */
  readonly tempest: Uint16Array;
  /** Ticks before slot s's tempest blades may hit actor t again: index s * ACTOR_CAPACITY + t. */
  readonly tempestRehit: Uint8Array;
  /** Ticks of whole-game hit-stop left (single player only, SPEC §4.4). */
  hitStop = 0;
  /** Fire that touched the ground this tick; zones.ts lights oil and grass from it. */
  readonly fireTouches = {
    count: 0,
    x: new Float64Array(32),
    y: new Float64Array(32),
    r: new Float64Array(32),
    source: new Int16Array(32),
  };
  /** What happened during the last tick, for presentation. */
  readonly events = new SimEventQueue(256);
  readonly grid: SpatialHash;

  constructor(options: WorldOptions) {
    this.seed = options.seed;
    this.rng = new Rng(options.seed);
    this.arena = options.arena;
    this.training = options.training ?? false;
    this.actors = new ActorStore(ACTOR_CAPACITY);
    this.playerActor = new Int16Array(MAX_PLAYERS).fill(-1);
    this.playerLoadout = Array.from({ length: MAX_PLAYERS }, () => SPELLBLADE);
    this.playerWeapon = this.playerLoadout.map((l) => l.weapon);
    this.prevButtons = new Uint16Array(MAX_PLAYERS);
    this.buffered = new Uint8Array(MAX_PLAYERS);
    this.bufferExpires = new Int32Array(MAX_PLAYERS);
    this.cooldowns = new Uint16Array(MAX_PLAYERS * COOLDOWN_SLOTS);
    this.ultimate = new Float64Array(MAX_PLAYERS);
    this.tempest = new Uint16Array(MAX_PLAYERS);
    this.tempestRehit = new Uint8Array(MAX_PLAYERS * ACTOR_CAPACITY);
    const margin = options.arena.wall;
    this.grid = new SpatialHash(
      -margin,
      -margin,
      options.arena.width + margin,
      options.arena.height + margin,
      ACTOR_CAPACITY,
    );
    for (const prop of options.arena.props) {
      this.zones.spawn(
        prop.kind === 'oil' ? ZoneKind.Oil : ZoneKind.Grass,
        prop.x,
        prop.y,
        prop.radius,
        0,
        -1,
      );
    }
  }

  /** Number of player slots with a fighter. Two or more make hit-stop local (SPEC §4.4). */
  playerCount(): number {
    let n = 0;
    for (const index of this.playerActor) if (index >= 0) n++;
    return n;
  }
}

/** Gives a player slot a new loadout; cooldowns reset (Training swaps freely). */
export function setLoadout(world: World, slot: number, loadout: Loadout): void {
  world.playerLoadout[slot] = loadout;
  world.playerWeapon[slot] = loadout.weapon;
  world.cooldowns.fill(0, slot * COOLDOWN_SLOTS, slot * COOLDOWN_SLOTS + COOLDOWN_SLOTS);
  world.tempest[slot] = 0;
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

/** Spawns every training dummy post of the arena. */
export function spawnArenaDummies(world: World): void {
  for (const post of world.arena.dummies) spawnDummy(world, post.x, post.y);
}
