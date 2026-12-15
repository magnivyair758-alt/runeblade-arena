/**
 * The simulation world: everything that decides the outcome of a match, and nothing else.
 * Pure TypeScript: runs in a browser, in Node tests and (later) on the online host.
 */

import { ACTOR_CAPACITY, MAX_PLAYERS } from '../config/constants';
import type { ArenaDef, SpawnPoint } from '../content/arenas';
import { BOON_COUNT, MOD_COUNT } from '../content/boons';
import { SPELLBLADE, type Loadout } from '../content/loadouts';
import { TUNING } from '../content/tuning';
import type { WeaponDef } from '../content/weapons';
import { Rng } from '../core/rng';
import { ActorKind, ActorStore, TEAM_NEUTRAL } from './actors';
import { NavGrid } from './nav';
import { RunState } from './runState';
import { VersusState } from './versusState';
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
  /** The current room's arena; the Gauntlet changes it between rooms (setArena). */
  arena: ArenaDef;
  /** Training rules (props regrow, the ultimate charges itself); set by resetWorld. */
  training: boolean;
  readonly nav = new NavGrid();
  readonly run = new RunState();
  readonly versus = new VersusState();
  /** Attack tokens held on each player slot (SPEC §6.5). */
  readonly tokens: Uint8Array;
  /** Boon picks per slot: BOON_COUNT counts each. */
  readonly boonStacks: Uint8Array;
  /** Modifiers per slot from boons: MOD_COUNT each (content/boons Mod). */
  readonly mods: Float64Array;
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
    this.tokens = new Uint8Array(MAX_PLAYERS);
    this.boonStacks = new Uint8Array(MAX_PLAYERS * BOON_COUNT);
    this.mods = new Float64Array(MAX_PLAYERS * MOD_COUNT);
    this.run.reset();
    this.versus.reset();
    const margin = options.arena.wall;
    this.grid = new SpatialHash(
      -margin,
      -margin,
      options.arena.width + margin,
      options.arena.height + margin,
      ACTOR_CAPACITY,
    );
    furnish(this);
  }

  /** Number of player slots with a fighter. Two or more make hit-stop local (SPEC §4.4). */
  playerCount(): number {
    let n = 0;
    for (const index of this.playerActor) if (index >= 0) n++;
    return n;
  }
}

/** Walker radius kept clear of blocks by the navigation grid. */
const NAV_INFLATE = 30;

const PROP_ZONE = { oil: ZoneKind.Oil, grass: ZoneKind.Grass, lava: ZoneKind.Lava } as const;

/** Places the arena's props, barrels and navigation grid. */
function furnish(world: World): void {
  const arena = world.arena;
  for (const prop of arena.props)
    world.zones.spawn(PROP_ZONE[prop.kind], prop.x, prop.y, prop.radius, 0, -1);
  for (const b of arena.barrels) {
    world.actors.spawn(ActorKind.Barrel, TEAM_NEUTRAL, b.x, b.y, { radius: 24, hp: 1, poise: 1 });
  }
  world.nav.build(arena, NAV_INFLATE);
}

/**
 * Moves the world into another arena (the next Gauntlet room): clears enemies, barrels,
 * projectiles and zones, furnishes the new room and puts fighters on its spawn points.
 */
export function setArena(world: World, arena: ArenaDef): void {
  const a = world.actors;
  world.arena = arena;
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] === 1 && a.kind[i] !== ActorKind.Fighter) a.despawn(i);
  }
  world.projectiles.alive.fill(0);
  world.zones.alive.fill(0);
  world.run.pendingCount = 0;
  world.tokens.fill(0);
  furnish(world);
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const i = world.playerActor[slot];
    if (i < 0) continue;
    const spawn = arena.spawns[Math.min(slot, arena.spawns.length - 1)];
    a.x[i] = spawn.x;
    a.y[i] = spawn.y;
    a.vx[i] = 0;
    a.vy[i] = 0;
    a.kvx[i] = 0;
    a.kvy[i] = 0;
    a.clearStatuses(i);
  }
}

/**
 * Empties the world for a new mode or match: every actor, projectile, zone, buffer, meter, boon
 * and run state goes; the arena is furnished again. Fighters must be spawned afterwards.
 */
export function resetWorld(world: World, arena: ArenaDef, training: boolean): void {
  const a = world.actors;
  for (let i = 0; i < a.highWater; i++) if (a.alive[i] === 1) a.despawn(i);
  world.playerActor.fill(-1);
  world.projectiles.alive.fill(0);
  world.zones.alive.fill(0);
  world.prevButtons.fill(0);
  world.buffered.fill(0);
  world.cooldowns.fill(0);
  world.ultimate.fill(0);
  world.tempest.fill(0);
  world.tokens.fill(0);
  world.boonStacks.fill(0);
  world.mods.fill(0);
  world.hitStop = 0;
  world.run.reset();
  world.versus.reset();
  world.training = training;
  world.arena = arena;
  furnish(world);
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
