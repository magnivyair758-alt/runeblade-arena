import { describe, expect, it } from 'vitest';
import { TRAINING_SANCTUM } from '../../src/content/arenas';
import { createInputFrame, type InputFrame } from '../../src/core/inputFrame';
import { Rng } from '../../src/core/rng';
import { hashWorld } from '../../src/sim/hash';
import { stepWorld } from '../../src/sim/step';
import { TRAINING_LOADOUTS } from '../../src/content/loadouts';
import { setLoadout, spawnArenaDummies, spawnPlayerFighter, World } from '../../src/sim/world';

/** Plays a scripted match: inputs come from their own seeded generator, like a bot would. */
function run(seed: number, inputSeed: number, ticks: number): number[] {
  const world = new World({ seed, arena: TRAINING_SANCTUM, training: true });
  for (let slot = 0; slot < 4; slot++) {
    spawnPlayerFighter(world, slot);
    // Every loadout is in play: both weapons, all six spells, the ultimate.
    setLoadout(world, slot, TRAINING_LOADOUTS[slot % TRAINING_LOADOUTS.length]);
  }
  spawnArenaDummies(world);
  const script = new Rng(inputSeed);
  const inputs: InputFrame[] = [0, 1, 2, 3].map(() => createInputFrame());
  const checkpoints: number[] = [];
  for (let t = 0; t < ticks; t++) {
    for (const input of inputs) {
      if (script.chance(0.05)) {
        input.moveX = script.int(255) - 127;
        input.moveY = script.int(255) - 127;
        input.aim = script.int(65536);
      }
      // Presses of attack, skill, dash, spells and ultimate exercise combos, cancels, casts,
      // projectiles, statuses, reactions, zones, hit-stop and knockback.
      input.buttons = script.chance(0.12) ? 1 << script.int(7) : 0;
      input.tick = world.tick;
    }
    // World randomness must also be part of the state.
    world.rng.nextU32();
    stepWorld(world, inputs);
    if ((t + 1) % 600 === 0) checkpoints.push(hashWorld(world));
  }
  return checkpoints;
}

describe('determinism (SPEC §16.1)', () => {
  it('produces identical state hashes for two runs of 3,600 ticks', () => {
    const first = run(0xc0ffee, 99, 3600);
    const second = run(0xc0ffee, 99, 3600);
    expect(first).toHaveLength(6);
    expect(second).toEqual(first);
  });

  it('detects a different input script or seed', () => {
    const base = run(0xc0ffee, 99, 1200);
    expect(run(0xc0ffee, 100, 1200)).not.toEqual(base);
    expect(run(0xc0ffef, 99, 1200)).not.toEqual(base);
  });
});
