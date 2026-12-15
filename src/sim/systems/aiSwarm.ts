/**
 * The Sparkling (SPEC §6.3): packs of 6-10 that rush down the flow field, light a 0.5 s fuse on
 * contact and burst in fire, taking themselves with them.
 */

import { SPARKLING } from '../../content/enemies';
import { TEAM_ENEMY } from '../actors';
import { AiState } from '../aiState';
import { SimEventType } from '../events';
import type { World } from '../world';
import { attackEvent, chase, fill, setState, steer, T, targetDistance, windupEvent } from './ai';
import { dealArea } from './damage';
import { defeat } from './defeat';

export function stepSparkling(world: World, i: number): void {
  const a = world.actors;
  if (a.aiState[i] === AiState.Fuse) {
    steer(world, i, 0, 0, SPARKLING.speed);
    if (a.aiTimer[i] >= T.fuse) burst(world, i);
    return;
  }
  const d = targetDistance(world, i);
  if (d <= a.radius[i] + SPARKLING.fuseRange) {
    a.aiX[i] = a.x[i];
    a.aiY[i] = a.y[i];
    setState(world, i, AiState.Fuse);
    windupEvent(world, i);
    return;
  }
  chase(world, i, SPARKLING.speed, false);
}

/** A Sparkling bursts: fire around it, and it is gone. */
function burst(world: World, i: number): void {
  const a = world.actors;
  const spec = fill(SPARKLING.damage, 260, false);
  spec.element = SPARKLING.element;
  attackEvent(world, i, a.x[i], a.y[i]);
  const e = world.events.push(SimEventType.Explosion, world.tick, i);
  e.x = a.x[i];
  e.y = a.y[i];
  e.amount = SPARKLING.blastRadius;
  e.element = SPARKLING.element;
  const x = a.x[i];
  const y = a.y[i];
  defeat(world, -1, i, 1);
  dealArea(world, -1, x, y, SPARKLING.blastRadius, spec, 0, -1, TEAM_ENEMY);
}
