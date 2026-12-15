/**
 * Status timers and damage over time (SPEC §4.5): Burning deals 4 per second and Steam 2 per
 * second, in pulses every 0.5 s so damage numbers stay readable.
 */

import { Element } from '../../content/elements';
import { REACTION, STATUS } from '../../content/statuses';
import type { World } from '../world';
import { Mod } from '../../content/boons';
import { mod, slotOf } from './damage';
import { dealDot } from './defeat';
import { TICKS } from './reactions';
import { steamAt } from './zones';

const BURN_PULSE = STATUS.burning.dps * STATUS.dotPulseS;
const STEAM_PULSE = REACTION.steam.dps * STATUS.dotPulseS;

function down(arr: Uint16Array, i: number): void {
  if (arr[i] > 0) arr[i]--;
}

export function stepStatuses(world: World): void {
  const a = world.actors;
  const pulse = world.tick % TICKS.dotPulse === 0;
  for (let i = 0; i < a.highWater; i++) {
    if (a.alive[i] !== 1) continue;
    if (pulse) {
      if (a.burning[i] > 0) {
        const by = slotOf(world, a.burnSource[i]);
        dealDot(
          world,
          a.burnSource[i],
          i,
          BURN_PULSE * (1 + mod(world, by, Mod.BurnDps)),
          Element.Fire,
        );
      }
      const steam = steamAt(world, a.x[i], a.y[i]);
      if (steam >= 0) dealDot(world, world.zones.source[steam], i, STEAM_PULSE, Element.Fire);
    }
    down(a.burning, i);
    down(a.chilled, i);
    if (a.chilled[i] === 0) a.chillStacks[i] = 0;
    down(a.frozen, i);
    down(a.wet, i);
    down(a.oiled, i);
    down(a.rooted, i);
    down(a.stunned, i);
    down(a.shieldTicks, i);
    if (a.shieldTicks[i] === 0) a.shield[i] = 0;
  }
}
