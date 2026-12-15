/**
 * The Gauntlet run (SPEC §6.1): room intro, waves from the director, room clear, boon choice,
 * travel to the next room, the boss, victory or defeat. The world holds still while choosing.
 */

import { cos16, length2, sin16 } from '../../core/dmath';
import { Mod } from '../../content/boons';
import { ENEMY_DEFS, Species, SPARKLING, type SpeciesId } from '../../content/enemies';
import { EMBER_FORGE_RUN, RUN_TIMING } from '../../content/gauntlet';
import { secondsToTicks } from '../../content/tuning';
import { ActorKind, TEAM_ENEMY } from '../actors';
import { AiState } from '../aiState';
import { SimEventType } from '../events';
import { PENDING_CAPACITY, RunPhase, type RunPhaseId } from '../runState';
import { Buffered, setArena, type World } from '../world';
import { offerBoons, takeBoon } from './boons';
import { mod } from './damage';

const TICKS = {
  intro: secondsToTicks(RUN_TIMING.introS),
  bossIntro: secondsToTicks(RUN_TIMING.bossIntroS),
  clear: secondsToTicks(RUN_TIMING.clearS),
  travel: secondsToTicks(RUN_TIMING.travelS),
  waveMax: secondsToTicks(RUN_TIMING.waveMaxS),
  waveMin: secondsToTicks(RUN_TIMING.waveMinS),
  spawn: secondsToTicks(RUN_TIMING.spawnTelegraphS),
  chooseMax: secondsToTicks(RUN_TIMING.chooseMaxS),
} as const;

/** Spawns an enemy of a species at (x, y). */
export function spawnEnemy(world: World, species: SpeciesId, x: number, y: number): number {
  const def = ENEMY_DEFS[species];
  const stats = { radius: def.radius, hp: def.hp, poise: def.poise };
  const i = world.actors.spawn(ActorKind.Enemy, TEAM_ENEMY, x, y, stats);
  if (i < 0) return -1;
  const a = world.actors;
  a.species[i] = species;
  a.aiState[i] = AiState.Emerge;
  a.aiTimer[i] = 0;
  a.aiCooldown[i] = species === Species.Cinderhulk ? 0 : 20 + world.rng.int(30);
  const e = world.events.push(SimEventType.Spawned, world.tick, i);
  e.amount = species;
  e.x = x;
  e.y = y;
  return i;
}

function setPhase(world: World, phase: RunPhaseId): void {
  world.run.phase = phase;
  const e = world.events.push(SimEventType.RunPhase, world.tick, -1);
  e.amount = phase;
  e.x = world.run.room;
}

/** Starts an Ember Forge run in this world (players must already be spawned). */
export function startGauntlet(world: World): void {
  world.run.reset();
  world.run.room = 0;
  setArena(world, EMBER_FORGE_RUN[0].arena);
  setPhase(world, RunPhase.Intro);
}

export function enemiesAlive(world: World): number {
  const a = world.actors;
  let n = 0;
  for (let i = 0; i < a.highWater; i++) if (a.alive[i] === 1 && a.kind[i] === ActorKind.Enemy) n++;
  return n;
}

function fightersStanding(world: World): number {
  let n = 0;
  for (const f of world.playerActor) {
    if (f >= 0 && world.actors.alive[f] === 1 && world.actors.hp[f] > 0) n++;
  }
  return n;
}

/** A spawn point far from every fighter (the furthest of a few seeded picks). */
function spawnPoint(world: World): number {
  const spots = world.arena.enemySpawns;
  const a = world.actors;
  let best = 0;
  let bestD = -1;
  for (let k = 0; k < 4; k++) {
    const s = world.rng.int(spots.length);
    let near = Infinity;
    for (const f of world.playerActor) {
      if (f >= 0 && a.hp[f] > 0)
        near = Math.min(near, length2(a.x[f] - spots[s].x, a.y[f] - spots[s].y));
    }
    if (near > bestD) {
      bestD = near;
      best = s;
    }
  }
  return best;
}

function queue(world: World, species: SpeciesId, x: number, y: number, delay: number): void {
  const run = world.run;
  if (run.pendingCount >= PENDING_CAPACITY) return;
  const k = run.pendingCount++;
  run.spawnSpecies[k] = species;
  run.spawnX[k] = x;
  run.spawnY[k] = y;
  run.spawnAt[k] = world.tick + TICKS.spawn + delay;
  const e = world.events.push(SimEventType.SpawnMark, world.tick, -1);
  e.amount = species;
  e.x = x;
  e.y = y;
}

/** Spends a wave's budget on the room's species (SPEC §6.1 rooms, §6.3 enemies). */
function startWave(world: World): void {
  const run = world.run;
  const plan = EMBER_FORGE_RUN[run.room];
  let budget = plan.waves[run.wave];
  let count = 0;
  let first = run.wave === 0 && plan.debut !== null;
  const spots = world.arena.enemySpawns;
  while (budget > 0 && count < 16) {
    let species: SpeciesId =
      first && plan.debut !== null ? plan.debut : plan.species[world.rng.int(plan.species.length)];
    first = false;
    let cost = ENEMY_DEFS[species].cost;
    if (cost > budget) {
      species = Species.Husk;
      cost = 1;
    }
    budget -= cost;
    const s = spots[spawnPoint(world)];
    const delay = count * 6;
    if (species === Species.Sparkling) {
      const pack = SPARKLING.packMin + world.rng.int(SPARKLING.packMax - SPARKLING.packMin + 1);
      for (let k = 0; k < pack; k++) {
        const angle = Math.round((k / pack) * 65536) & 0xffff;
        queue(world, species, s.x + cos16(angle) * 46, s.y + sin16(angle) * 46, delay);
        count++;
      }
    } else {
      const jx = (world.rng.float() - 0.5) * 60;
      const jy = (world.rng.float() - 0.5) * 60;
      queue(world, species, s.x + jx, s.y + jy, delay);
      count++;
    }
  }
  run.wave++;
  run.waveSize = count;
  run.waveTimer = 0;
  const e = world.events.push(SimEventType.Wave, world.tick, -1);
  e.amount = run.wave;
}

/** Brings queued enemies in when their marks run out (and while there is room). */
function arrive(world: World): void {
  const run = world.run;
  let k = 0;
  while (k < run.pendingCount) {
    if (run.spawnAt[k] > world.tick || enemiesAlive(world) >= RUN_TIMING.maxAlive) {
      k++;
      continue;
    }
    spawnEnemy(world, run.spawnSpecies[k] as SpeciesId, run.spawnX[k], run.spawnY[k]);
    // Remove by moving the last entry here (order does not matter).
    const last = --run.pendingCount;
    run.spawnSpecies[k] = run.spawnSpecies[last];
    run.spawnX[k] = run.spawnX[last];
    run.spawnY[k] = run.spawnY[last];
    run.spawnAt[k] = run.spawnAt[last];
  }
}

function heal(world: World, share: number): void {
  const a = world.actors;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const f = world.playerActor[slot];
    if (f < 0) continue;
    // Downed partners stand up again between rooms.
    if (a.hp[f] <= 0) a.hp[f] = a.maxHp[f] * 0.5;
    const amount = a.maxHp[f] * (share + mod(world, slot, Mod.RoomHeal));
    a.hp[f] = Math.min(a.maxHp[f], a.hp[f] + amount);
  }
}

function fight(world: World): void {
  const run = world.run;
  const plan = EMBER_FORGE_RUN[run.room];
  arrive(world);
  run.waveTimer++;
  if (plan.boss) {
    if (run.boss >= 0 && world.actors.alive[run.boss] !== 1) setPhase(world, RunPhase.Victory);
    return;
  }
  const alive = enemiesAlive(world);
  const waitingFor = run.pendingCount;
  if (run.wave < plan.waves.length) {
    const fewLeft =
      alive + waitingFor <= Math.max(2, Math.floor(run.waveSize * RUN_TIMING.nextWaveAt));
    const due = (fewLeft && run.waveTimer >= TICKS.waveMin) || run.waveTimer >= TICKS.waveMax;
    if (run.wave === 0 || due) startWave(world);
    return;
  }
  if (alive === 0 && waitingFor === 0) {
    heal(world, RUN_TIMING.clearHeal);
    setPhase(world, RunPhase.Clear);
  }
}

function choose(world: World): void {
  const run = world.run;
  let waiting = 0;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    if (world.playerActor[slot] < 0 || run.picked[slot] >= 0) continue;
    const index = world.buffered[slot] - Buffered.Spell1;
    if (index >= 0 && index <= 2) {
      world.buffered[slot] = Buffered.None;
      takeBoon(world, slot, index);
    } else if (run.timer >= TICKS.chooseMax) {
      takeBoon(world, slot, 0);
    } else {
      waiting++;
    }
  }
  if (waiting === 0) setPhase(world, RunPhase.Travel);
}

function clearBuffers(world: World): void {
  for (let slot = 0; slot < world.buffered.length; slot++) world.buffered[slot] = Buffered.None;
}

/** Advances the run by one tick. */
export function stepRun(world: World): void {
  const run = world.run;
  if (run.phase === RunPhase.None) return;
  run.timer++;
  if (!run.holding()) run.ticks++;
  const over = run.phase === RunPhase.Victory || run.phase === RunPhase.Defeat;
  if (!over && fightersStanding(world) === 0) {
    setPhase(world, RunPhase.Defeat);
    return;
  }
  const plan = EMBER_FORGE_RUN[run.room];
  switch (run.phase) {
    case RunPhase.Intro:
      if (run.timer >= (plan.boss ? TICKS.bossIntro : TICKS.intro)) {
        if (plan.boss)
          run.boss = spawnEnemy(
            world,
            Species.Cinderhulk,
            world.arena.width / 2,
            world.arena.height * 0.38,
          );
        setPhase(world, RunPhase.Fight);
      }
      break;
    case RunPhase.Fight:
      fight(world);
      break;
    case RunPhase.Clear:
      if (run.timer >= TICKS.clear) {
        for (let slot = 0; slot < world.playerActor.length; slot++) {
          if (world.playerActor[slot] >= 0) offerBoons(world, slot);
        }
        clearBuffers(world);
        if (RUN_TIMING.autoBoon) {
          for (let slot = 0; slot < world.playerActor.length; slot++) {
            if (world.playerActor[slot] >= 0) takeBoon(world, slot, 0);
          }
          setPhase(world, RunPhase.Travel);
        } else {
          setPhase(world, RunPhase.Choose);
        }
      }
      break;
    case RunPhase.Choose:
      choose(world);
      break;
    case RunPhase.Travel:
      if (run.timer >= TICKS.travel) {
        run.room++;
        run.wave = 0;
        run.waveSize = 0;
        setArena(world, EMBER_FORGE_RUN[run.room].arena);
        clearBuffers(world);
        setPhase(world, RunPhase.Intro);
      }
      break;
    default:
      break;
  }
}
