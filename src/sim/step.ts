/**
 * One simulation tick. Systems run in a fixed order; the order is part of determinism.
 */

import type { InputFrame } from '../core/inputFrame';
import { TICK_S } from '../content/tuning';
import { stepFighterMovement } from './systems/movement';
import type { World } from './world';

/**
 * Advances the world by one tick.
 * @param inputs input per player slot for this tick (index = slot).
 */
export function stepWorld(world: World, inputs: readonly (InputFrame | undefined)[]): void {
  stepFighterMovement(world, inputs, TICK_S);
  world.tick++;
}
