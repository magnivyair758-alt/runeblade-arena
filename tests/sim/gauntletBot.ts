import { SPELLBLADE } from '../../src/content/loadouts';
import { TRAINING_SANCTUM } from '../../src/content/arenas';
import { Button, createInputFrame, type InputFrame } from '../../src/core/inputFrame';
import { atan2Angle } from '../../src/core/dmath';
import { ActorKind } from '../../src/sim/actors';
import { AiState } from '../../src/sim/aiState';
import { RunPhase } from '../../src/sim/runState';
import { stepWorld } from '../../src/sim/step';
import { startGauntlet } from '../../src/sim/systems/run';
import { setLoadout, spawnPlayerFighter, World } from '../../src/sim/world';
import { ZoneKind } from '../../src/sim/zones';

/**
 * A simple scripted player: walks to the nearest enemy, swings, casts spells off cooldown, uses
 * the ultimate when full, dashes out of telegraphs and marked ground. Good enough to see whether
 * a run can be finished and how long it takes; a human plays better and worse.
 */
export function botInput(world: World, input: InputFrame): void {
  const a = world.actors;
  const me = world.playerActor[0];
  input.buttons = 0;
  input.moveX = 0;
  input.moveY = 0;
  if (world.run.phase === RunPhase.Choose) {
    if (world.tick % 2 === 0) input.buttons = Button.Spell1;
    return;
  }
  let best = -1;
  let bestD = Infinity;
  let danger = -1;
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1 || a.kind[i] !== ActorKind.Enemy) continue;
    const d = Math.hypot(a.x[i] - a.x[me], a.y[i] - a.y[me]);
    if (d < bestD) {
      bestD = d;
      best = i;
    }
    if ((a.aiState[i] === AiState.Windup || a.aiState[i] === AiState.Fuse) && d < a.radius[i] + 220)
      danger = i;
  }
  // Incoming shots: sidestep anything hostile flying at us.
  const ps = world.projectiles;
  for (let p = 0; p < ps.highWater; p++) {
    if (ps.alive[p] !== 1 || ps.team[p] === a.team[me]) continue;
    const rx = a.x[me] - ps.x[p];
    const ry = a.y[me] - ps.y[p];
    const along = (rx * ps.vx[p] + ry * ps.vy[p]) / (Math.hypot(ps.vx[p], ps.vy[p]) || 1);
    const miss = Math.abs(rx * ps.vy[p] - ry * ps.vx[p]) / (Math.hypot(ps.vx[p], ps.vy[p]) || 1);
    if (along > 0 && along < 260 && miss < 40) {
      input.aim = atan2Angle(-ry, -rx);
      input.moveX = Math.round((ps.vy[p] / Math.hypot(ps.vx[p], ps.vy[p])) * 127);
      input.moveY = Math.round((-ps.vx[p] / Math.hypot(ps.vx[p], ps.vy[p])) * 127);
      if (along < 150) input.buttons |= Button.Dash;
      return;
    }
  }
  const zs = world.zones;
  for (let z = 0; z < zs.highWater; z++) {
    if (zs.alive[z] !== 1 || (zs.kind[z] !== ZoneKind.Mark && zs.kind[z] !== ZoneKind.Lava))
      continue;
    if (Math.hypot(zs.x[z] - a.x[me], zs.y[z] - a.y[me]) < zs.radius[z] + 30) danger = -2 - z;
  }
  if (best < 0) {
    // Nothing to fight: drift to the middle.
    const dx = world.arena.width / 2 - a.x[me];
    const dy = world.arena.height / 2 - a.y[me];
    const d = Math.hypot(dx, dy);
    if (d > 60) {
      input.moveX = Math.round((dx / d) * 127);
      input.moveY = Math.round((dy / d) * 127);
    }
    return;
  }
  const dx = a.x[best] - a.x[me];
  const dy = a.y[best] - a.y[me];
  input.aim = atan2Angle(dy, dx);
  const reach = a.radius[best] + 90;
  if (danger !== -1) {
    // Sidestep: dash at right angles to the threat.
    const tx = danger >= 0 ? a.x[danger] : zs.x[-2 - danger];
    const ty = danger >= 0 ? a.y[danger] : zs.y[-2 - danger];
    const ax = a.x[me] - tx;
    const ay = a.y[me] - ty;
    const len = Math.hypot(ax, ay) || 1;
    input.moveX = Math.round(((ax / len) * 0.6 + (-ay / len) * 0.8) * 127);
    input.moveY = Math.round(((ay / len) * 0.6 + (ax / len) * 0.8) * 127);
    if (world.tick % 3 === 0) input.buttons |= Button.Dash;
  } else if (bestD > reach) {
    input.moveX = Math.round((dx / bestD) * 127);
    input.moveY = Math.round((dy / bestD) * 127);
  }
  if (bestD < reach + 30 && world.tick % 2 === 0) input.buttons |= Button.Attack;
  const spellPress = [Button.Spell1, Button.Spell2, Button.Spell3][Math.floor(world.tick / 40) % 3];
  if (bestD < 360 && world.tick % 40 === 0) input.buttons |= spellPress;
  if (world.ultimate[0] >= 100 && world.tick % 2 === 0) input.buttons |= Button.Ultimate;
}

export interface BotResult {
  outcome: 'victory' | 'defeat' | 'timeout';
  /** Minutes of play (boon choice excluded). */
  minutes: number;
  room: number;
  kills: number;
  hpLeft: number;
}

export function playGauntlet(seed: number, maxMinutes = 30, immortal = false): BotResult {
  const world = new World({ seed, arena: TRAINING_SANCTUM });
  spawnPlayerFighter(world, 0);
  setLoadout(world, 0, SPELLBLADE);
  startGauntlet(world);
  const input = createInputFrame();
  const limit = maxMinutes * 60 * 60;
  for (let t = 0; t < limit; t++) {
    input.tick = world.tick;
    botInput(world, input);
    stepWorld(world, [input]);
    if (immortal) world.actors.hp[world.playerActor[0]] = world.actors.maxHp[world.playerActor[0]];
    const p = world.run.phase;
    if (p === RunPhase.Victory || p === RunPhase.Defeat) break;
  }
  const p = world.run.phase;
  return {
    outcome: p === RunPhase.Victory ? 'victory' : p === RunPhase.Defeat ? 'defeat' : 'timeout',
    minutes: world.run.ticks / 3600,
    room: world.run.room,
    kills: world.run.kills,
    hpLeft: world.actors.hp[world.playerActor[0]],
  };
}
