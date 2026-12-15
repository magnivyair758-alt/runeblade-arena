/**
 * Battleground rounds (SPEC §6.1 Versus): free-for-all; the last fighter standing takes the
 * round; first to 3 rounds wins the match. Each round starts fresh on the spawn points.
 */

import { secondsToTicks } from '../../content/tuning';
import { ActorKind } from '../actors';
import { SimEventType } from '../events';
import { ROUNDS_TO_WIN, VersusPhase, type VersusPhaseId } from '../versusState';
import { setArena, type World } from '../world';

const TICKS = { intro: secondsToTicks(2.2), roundEnd: secondsToTicks(2.6) } as const;

function setPhase(world: World, phase: VersusPhaseId): void {
  world.versus.phase = phase;
  const e = world.events.push(SimEventType.VersusPhase, world.tick, -1);
  e.amount = phase;
  e.x = world.versus.round;
  e.y = world.versus.roundWinner;
}

/** Puts every fighter back on its spawn point at full health; the arena is reset. */
function freshRound(world: World): void {
  setArena(world, world.arena);
  const a = world.actors;
  for (const f of world.playerActor) {
    if (f < 0) continue;
    a.hp[f] = a.maxHp[f];
    a.poise[f] = a.maxPoise[f];
    a.setAction(f, 0);
    a.invulnerable[f] = 0;
    a.dashCooldown[f] = 0;
  }
  world.cooldowns.fill(0);
  world.tempest.fill(0);
  world.ultimate.fill(0);
  world.versus.round++;
  world.versus.roundWinner = -1;
  setPhase(world, VersusPhase.Intro);
}

/** Starts a Battleground match with the fighters already spawned. */
export function startBattleground(world: World): void {
  world.versus.reset();
  freshRound(world);
}

function standing(world: World): number {
  let n = 0;
  for (const f of world.playerActor) {
    if (
      f >= 0 &&
      world.actors.alive[f] === 1 &&
      world.actors.kind[f] === ActorKind.Fighter &&
      world.actors.hp[f] > 0
    )
      n++;
  }
  return n;
}

export function stepVersus(world: World): void {
  const v = world.versus;
  if (v.phase === VersusPhase.None) return;
  v.timer++;
  switch (v.phase) {
    case VersusPhase.Intro:
      if (v.timer >= TICKS.intro) setPhase(world, VersusPhase.Fight);
      break;
    case VersusPhase.Fight:
      if (standing(world) <= 1) {
        let winner = -1;
        for (let slot = 0; slot < world.playerActor.length; slot++) {
          const f = world.playerActor[slot];
          if (f >= 0 && world.actors.hp[f] > 0) winner = slot;
        }
        v.roundWinner = winner;
        if (winner >= 0) v.wins[winner]++;
        setPhase(world, VersusPhase.RoundEnd);
      }
      break;
    case VersusPhase.RoundEnd:
      if (v.timer >= TICKS.roundEnd) {
        const champ =
          v.roundWinner >= 0 && v.wins[v.roundWinner] >= ROUNDS_TO_WIN ? v.roundWinner : -1;
        if (champ >= 0) {
          v.matchWinner = champ;
          setPhase(world, VersusPhase.MatchEnd);
        } else {
          freshRound(world);
        }
      }
      break;
    default:
      break;
  }
}
