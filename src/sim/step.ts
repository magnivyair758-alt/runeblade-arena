/**
 * One simulation tick. Systems run in a fixed order; the order is part of determinism.
 */

import type { InputFrame } from '../core/inputFrame';
import { Action } from './actors';
import { TICK_S, TUNING } from '../content/tuning';
import { stepActions } from './systems/actions';
import { stepAI } from './systems/ai';
import { stepRun } from './systems/run';
import { stepVersus } from './systems/versus';
import { stepHits } from './systems/hits';
import { holdBuffers, readIntents } from './systems/intent';
import { stepMovement } from './systems/movement';
import { stepProjectiles } from './systems/projectiles';
import { stepTempest } from './systems/spells';
import { stepStatuses } from './systems/statuses';
import { stepFreeze, stepUpkeep } from './systems/upkeep';
import { stepZones } from './systems/zones';
import type { World } from './world';

const TRAINING_FILL = TUNING.ultimate.trainingFillPerS * TICK_S;

/**
 * Advances the world by one tick.
 * @param inputs input per player slot for this tick (index = slot).
 */
export function stepWorld(world: World, inputs: readonly (InputFrame | undefined)[]): void {
  world.events.clear();
  readIntents(world, inputs);
  if (world.run.holding() || world.versus.holding()) {
    // Boon choice, travel, round intros and end screens: only the run or match moves.
    stepRun(world);
    stepVersus(world);
    world.tick++;
    return;
  }
  if (world.hitStop > 0) {
    // Single-player hit-stop: the whole game holds still; presses wait in the buffer.
    world.hitStop--;
    holdBuffers(world);
    world.tick++;
    return;
  }
  // Casts resolve in stepActions and need current positions in the grid.
  world.grid.rebuild(world.actors);
  stepFreeze(world);
  stepActions(world, inputs);
  stepAI(world);
  stepMovement(world, inputs, TICK_S);
  stepHits(world);
  stepProjectiles(world);
  stepTempest(world);
  stepZones(world);
  stepStatuses(world);
  stepUpkeep(world);
  stepRun(world);
  stepVersus(world);
  if (world.training) {
    const a = world.actors;
    for (let slot = 0; slot < world.ultimate.length; slot++) {
      const i = world.playerActor[slot];
      // No refill while the ultimate is being cast or is running.
      const castingUltimate =
        i >= 0 &&
        a.action[i] === Action.Cast &&
        a.castSpell[i] === world.playerLoadout[slot].ultimate.id;
      if (i >= 0 && world.tempest[slot] === 0 && !castingUltimate) {
        world.ultimate[slot] = Math.min(TUNING.ultimate.max, world.ultimate[slot] + TRAINING_FILL);
      }
    }
  }
  world.tick++;
}
