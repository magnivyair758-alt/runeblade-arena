/**
 * Turns each player's InputFrame into intents: button presses (edges) and the 120 ms input buffer
 * (SPEC §4.4), so a press slightly before an action can start is not lost.
 */

import { Button, type InputFrame } from '../../core/inputFrame';
import { msToTicks, TUNING } from '../../content/tuning';
import { Buffered, type World } from '../world';

const BUFFER_TICKS = msToTicks(TUNING.inputBufferMs);

/** Records new presses into the buffer. Dash wins over attack when both are pressed together. */
export function readIntents(world: World, inputs: readonly (InputFrame | undefined)[]): void {
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const input = inputs[slot];
    const buttons = input ? input.buttons : 0;
    const pressed = buttons & ~world.prevButtons[slot];
    world.prevButtons[slot] = buttons;
    if (pressed & Button.Dash) {
      world.buffered[slot] = Buffered.Dash;
      world.bufferExpires[slot] = world.tick + BUFFER_TICKS;
    } else if (pressed & Button.Attack) {
      world.buffered[slot] = Buffered.Attack;
      world.bufferExpires[slot] = world.tick + BUFFER_TICKS;
    } else if (world.buffered[slot] !== Buffered.None && world.tick > world.bufferExpires[slot]) {
      world.buffered[slot] = Buffered.None;
    }
  }
}

/** During whole-game hit-stop nothing ages: keep buffered presses alive for the frozen tick. */
export function holdBuffers(world: World): void {
  for (let slot = 0; slot < world.bufferExpires.length; slot++) world.bufferExpires[slot]++;
}
