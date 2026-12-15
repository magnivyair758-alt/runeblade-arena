/**
 * Boons (SPEC §6.1): offers of 3 after each room, picks, and the modifiers they add up to.
 * Offers are seeded by the run, so a Daily Trial is the same for everyone.
 */

import { BOONS, BOON_COUNT, Mod, MOD_COUNT } from '../../content/boons';
import { SimEventType } from '../events';
import { OFFER_SIZE } from '../runState';
import type { World } from '../world';

/** Recomputes a slot's modifiers from its picks. */
export function recomputeMods(world: World, slot: number): void {
  const base = slot * MOD_COUNT;
  world.mods.fill(0, base, base + MOD_COUNT);
  for (const boon of BOONS) {
    const stacks = world.boonStacks[slot * BOON_COUNT + boon.id];
    if (stacks > 0 && boon.wired) world.mods[base + boon.mod] += boon.value * stacks;
  }
}

/** Draws three different boons the slot can still take. */
export function offerBoons(world: World, slot: number): void {
  const offers = world.run.offers;
  let filled = 0;
  for (let attempt = 0; attempt < 200 && filled < OFFER_SIZE; attempt++) {
    const boon = BOONS[world.rng.int(BOONS.length)];
    if (!boon.wired || world.boonStacks[slot * BOON_COUNT + boon.id] >= boon.max) continue;
    let taken = false;
    for (let k = 0; k < filled; k++) if (offers[slot * OFFER_SIZE + k] === boon.id) taken = true;
    if (taken) continue;
    offers[slot * OFFER_SIZE + filled++] = boon.id;
  }
  for (let k = filled; k < OFFER_SIZE; k++) {
    offers[slot * OFFER_SIZE + k] = offers[slot * OFFER_SIZE + Math.max(0, filled - 1)];
  }
  world.run.picked[slot] = -1;
}

/** Takes offer `index` (0-2) for a slot. */
export function takeBoon(world: World, slot: number, index: number): void {
  const id = world.run.offers[slot * OFFER_SIZE + index];
  const boon = BOONS[id];
  world.boonStacks[slot * BOON_COUNT + id]++;
  recomputeMods(world, slot);
  world.run.picked[slot] = index;
  if (boon.mod === Mod.MaxHp) {
    const f = world.playerActor[slot];
    if (f >= 0) {
      world.actors.maxHp[f] += boon.value;
      world.actors.hp[f] += boon.value;
    }
  }
  const e = world.events.push(SimEventType.BoonTaken, world.tick, slot);
  e.amount = id;
}
