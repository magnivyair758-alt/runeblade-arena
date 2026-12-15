import { describe, expect, it } from 'vitest';
import { FORGE_PIT, TRAINING_SANCTUM } from '../../src/content/arenas';
import { ELEMENTALIST, SPELLBLADE, STORMCALLER } from '../../src/content/loadouts';
import { TUNING } from '../../src/content/tuning';
import { createInputFrame, Button } from '../../src/core/inputFrame';
import { FighterBot, type Difficulty } from '../../src/game/bots';
import { Action } from '../../src/sim/actors';
import { SimEventType } from '../../src/sim/events';
import { stepWorld } from '../../src/sim/step';
import { dealHit, makeSpec } from '../../src/sim/systems/damage';
import { startBattleground } from '../../src/sim/systems/versus';
import { VersusPhase } from '../../src/sim/versusState';
import { resetWorld, setLoadout, spawnPlayerFighter, World } from '../../src/sim/world';

function match(seed: number, difficulty: Difficulty): { world: World; ticks: number } {
  const world = new World({ seed, arena: TRAINING_SANCTUM });
  resetWorld(world, FORGE_PIT, false);
  const loadouts = [SPELLBLADE, ELEMENTALIST, STORMCALLER, SPELLBLADE];
  for (let slot = 0; slot < 4; slot++) {
    spawnPlayerFighter(world, slot);
    setLoadout(world, slot, loadouts[slot]);
  }
  startBattleground(world);
  const bots = [0, 1, 2, 3].map((slot) => new FighterBot(slot, difficulty, seed * 10 + slot));
  const inputs = bots.map(() => createInputFrame());
  let t = 0;
  for (; t < 60 * 60 * 8 && world.versus.phase !== VersusPhase.MatchEnd; t++) {
    bots.forEach((b, k) => {
      b.think(world, inputs[k]);
    });
    stepWorld(world, inputs);
  }
  return { world, ticks: t };
}

describe('Battleground (SPEC §6.1 Versus, §6.5 bots)', () => {
  it('four bots play a match to the end: someone wins 3 rounds', () => {
    const { world, ticks } = match(4, 'normal');
    expect(world.versus.phase).toBe(VersusPhase.MatchEnd);
    expect(world.versus.wins[world.versus.matchWinner]).toBe(3);
    // A few minutes, not forever.
    expect(ticks / 3600).toBeLessThan(8);
  }, 120000);

  it('a parry cancels the blow and staggers the attacker; a block lets 20% through', () => {
    const world = new World({ seed: 1, arena: TRAINING_SANCTUM });
    const p = spawnPlayerFighter(world, 0, 1000, 700);
    const q = spawnPlayerFighter(world, 1, 1100, 700);
    const a = world.actors;
    a.aim[q] = 32768; // facing the attacker
    a.setAction(q, Action.Guard);
    const spec = makeSpec();
    spec.damage = 20;
    dealHit(world, p, q, spec, 0, 0);
    expect(a.hp[q]).toBe(a.maxHp[q]);
    expect(a.action[p]).toBe(Action.Stagger);
    a.actionTick[q] = 60; // long past the parry window
    dealHit(world, p, q, spec, 0, 0);
    expect(a.maxHp[q] - a.hp[q]).toBeCloseTo(20 * TUNING.guard.blockScale, 6);
  });

  it('a launched fighter that hits a wall takes a wall-bang', () => {
    const world = new World({ seed: 1, arena: TRAINING_SANCTUM });
    const p = spawnPlayerFighter(world, 0, 1200, 700);
    const q = spawnPlayerFighter(world, 1, 60, 700);
    const a = world.actors;
    a.kvx[q] = -900;
    const input = createInputFrame();
    let banged = false;
    for (let t = 0; t < 10; t++) {
      stepWorld(world, [input, input]);
      for (let k = 0; k < world.events.count; k++)
        if (world.events.items[k].type === SimEventType.WallHit) banged = true;
    }
    expect(banged).toBe(true);
    expect(a.hp[q]).toBe(a.maxHp[q] - TUNING.wall.damage);
    expect(a.kvx[q]).toBeGreaterThanOrEqual(0);
    expect(p).toBeGreaterThanOrEqual(0);
    expect(Button.Skill).toBe(2);
  });
});
