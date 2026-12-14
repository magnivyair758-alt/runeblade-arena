/**
 * Per-tick bookkeeping: hit-stop timers, time since last hit, poise regeneration (SPEC §4.4) and
 * training-dummy resets.
 */

import { secondsToTicks, TUNING } from '../../content/tuning';
import { ActorKind } from '../actors';
import type { World } from '../world';

const POISE_REGEN_TICKS = secondsToTicks(TUNING.poise.regenDelayS);
const DUMMY_RESET_TICKS = secondsToTicks(TUNING.dummy.resetS);

/** Counts down local hit-stop; returns nothing. Runs before actions so frozen actors wait. */
export function stepFreeze(world: World): void {
  const a = world.actors;
  for (let i = 0; i < a.highWater; i++) if (a.freeze[i] > 0) a.freeze[i]--;
}

export function stepUpkeep(world: World): void {
  const a = world.actors;
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1) continue;
    if (a.sinceHit[i] < 0xffff) a.sinceHit[i]++;
    if (a.sinceHit[i] === POISE_REGEN_TICKS) a.poise[i] = a.maxPoise[i];
    if (a.kind[i] === ActorKind.Dummy && a.sinceHit[i] === DUMMY_RESET_TICKS) a.hp[i] = a.maxHp[i];
  }
}
