/**
 * Turns each player's InputFrame into intents: button presses (edges) and the 120 ms input buffer
 * (SPEC §4.4), so a press slightly before an action can start is not lost. One action is buffered
 * at a time; on simultaneous presses dash wins, then the ultimate, spells, the skill, the attack.
 */

import { Button, type InputFrame } from '../../core/inputFrame';
import { msToTicks, TUNING } from '../../content/tuning';
import { Buffered, type World } from '../world';

const BUFFER_TICKS = msToTicks(TUNING.inputBufferMs);

const PRIORITY: readonly (readonly [number, number])[] = [
  [Button.Dash, Buffered.Dash],
  [Button.Ultimate, Buffered.Ultimate],
  [Button.Spell1, Buffered.Spell1],
  [Button.Spell2, Buffered.Spell2],
  [Button.Spell3, Buffered.Spell3],
  [Button.Skill, Buffered.Skill],
  [Button.Attack, Buffered.Attack],
];

export function readIntents(world: World, inputs: readonly (InputFrame | undefined)[]): void {
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const input = inputs[slot];
    const buttons = input ? input.buttons : 0;
    const pressed = buttons & ~world.prevButtons[slot];
    world.prevButtons[slot] = buttons;
    let took = false;
    for (const [bit, action] of PRIORITY) {
      if ((pressed & bit) === 0) continue;
      world.buffered[slot] = action;
      world.bufferExpires[slot] = world.tick + BUFFER_TICKS;
      took = true;
      break;
    }
    if (took) continue;
    if (world.buffered[slot] !== Buffered.None && world.tick > world.bufferExpires[slot]) {
      world.buffered[slot] = Buffered.None;
    }
    // Hold-to-fire weapons (staff) keep a fresh Attack in the buffer while the button is held.
    if (
      world.buffered[slot] === Buffered.None &&
      buttons & Button.Attack &&
      world.playerWeapon[slot].autoRepeat
    ) {
      world.buffered[slot] = Buffered.Attack;
      world.bufferExpires[slot] = world.tick + BUFFER_TICKS;
    }
  }
}

/** During whole-game hit-stop nothing ages: keep buffered presses alive for the frozen tick. */
export function holdBuffers(world: World): void {
  for (let slot = 0; slot < world.bufferExpires.length; slot++) world.bufferExpires[slot]++;
}
