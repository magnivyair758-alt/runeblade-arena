/**
 * State hash: the same seed and inputs must always give the same hash (SPEC §11.2).
 * Used by the determinism tests now, and by the desync detector of debug builds later.
 */

import type { World } from './world';

const FNV_OFFSET = 0x811c9dc5;
const FNV_PRIME = 0x01000193;

function hashBytes(h: number, bytes: Uint8Array): number {
  let hash = h;
  for (let i = 0; i < bytes.length; i++) {
    hash ^= bytes[i];
    hash = Math.imul(hash, FNV_PRIME);
  }
  return hash;
}

function hashU32(h: number, value: number): number {
  let hash = h;
  for (let shift = 0; shift < 32; shift += 8) {
    hash ^= (value >>> shift) & 0xff;
    hash = Math.imul(hash, FNV_PRIME);
  }
  return hash;
}

/**
 * 32-bit FNV-1a hash of everything that decides the outcome: tick, RNG state, actors, projectiles,
 * zones and per-slot state. Loadouts are content references, set from inputs, not hashed.
 */
export function hashWorld(world: World): number {
  let h = FNV_OFFSET;
  h = hashU32(h, world.tick);
  h = hashU32(h, world.hitStop);
  for (const word of world.rng.getState()) h = hashU32(h, word);
  for (const view of world.actors.byteViews()) h = hashBytes(h, view);
  for (const view of world.projectiles.byteViews()) h = hashBytes(h, view);
  for (const view of world.zones.byteViews()) h = hashBytes(h, view);
  for (const view of world.run.byteViews()) h = hashBytes(h, view);
  for (const view of world.versus.byteViews()) h = hashBytes(h, view);
  for (const slots of [
    world.playerActor,
    world.prevButtons,
    world.buffered,
    world.bufferExpires,
    world.cooldowns,
    world.ultimate,
    world.tempest,
    world.tempestRehit,
    world.tokens,
    world.boonStacks,
    world.mods,
  ]) {
    h = hashBytes(h, new Uint8Array(slots.buffer, slots.byteOffset, slots.byteLength));
  }
  return h >>> 0;
}
