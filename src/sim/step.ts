/**
 * One simulation tick. Systems run in a fixed order; the order is part of determinism.
 */

import type { InputFrame } from '../core/inputFrame';
import { TICK_S } from '../content/tuning';
import { stepActions } from './systems/actions';
import { stepHits } from './systems/hits';
import { holdBuffers, readIntents } from './systems/intent';
import { stepMovement } from './systems/movement';
import { stepFreeze, stepUpkeep } from './systems/upkeep';
import type { World } from './world';

/**
 * Advances the world by one tick.
 * @param inputs input per player slot for this tick (index = slot).
 */
export function stepWorld(world: World, inputs: readonly (InputFrame | undefined)[]): void {
  world.events.clear();
  readIntents(world, inputs);
  if (world.hitStop > 0) {
    // Single-player hit-stop: the whole game holds still; presses wait in the buffer.
    world.hitStop--;
    holdBuffers(world);
    world.tick++;
    return;
  }
  stepFreeze(world);
  stepActions(world, inputs);
  stepMovement(world, inputs, TICK_S);
  stepHits(world);
  stepUpkeep(world);
  world.tick++;
}
