import { describe, expect, it } from 'vitest';
import { FORGE_HALL, TRAINING_SANCTUM } from '../../src/content/arenas';
import { BOONS, Mod, MOD_COUNT } from '../../src/content/boons';
import { ATTACK_TOKENS, CINDERHULK, Species } from '../../src/content/enemies';
import { SPELLBLADE } from '../../src/content/loadouts';
import { createInputFrame } from '../../src/core/inputFrame';
import { ActorKind } from '../../src/sim/actors';
import { AiState } from '../../src/sim/aiState';
import { hashWorld } from '../../src/sim/hash';
import { NavGrid } from '../../src/sim/nav';
import { OFFER_SIZE, RunPhase } from '../../src/sim/runState';
import { stepWorld } from '../../src/sim/step';
import { offerBoons, takeBoon } from '../../src/sim/systems/boons';
import { dealHit, makeSpec } from '../../src/sim/systems/damage';
import { spawnEnemy, startGauntlet } from '../../src/sim/systems/run';
import { setArena, setLoadout, spawnPlayerFighter, World } from '../../src/sim/world';
import { botInput, playGauntlet } from './gauntletBot';

function forge(seed = 5): { world: World; me: number } {
  const world = new World({ seed, arena: TRAINING_SANCTUM });
  const me = spawnPlayerFighter(world, 0);
  setLoadout(world, 0, SPELLBLADE);
  setArena(world, FORGE_HALL);
  return { world, me };
}

describe('Gauntlet run (SPEC Phase 3)', () => {
  it('a full Ember Forge run can be finished: three rooms and the Cinderhulk', () => {
    const r = playGauntlet(2, 30, true);
    expect(r.outcome).toBe('victory');
    expect(r.room).toBe(3);
    // A scripted bot that never stops attacking; people take longer (target 10-15 min).
    expect(r.minutes).toBeGreaterThan(4);
    expect(r.minutes).toBeLessThan(12);
  }, 120000);

  it('is deterministic: the same seed and inputs give the same world', () => {
    const run = (): number => {
      const world = new World({ seed: 9, arena: TRAINING_SANCTUM });
      spawnPlayerFighter(world, 0);
      setLoadout(world, 0, SPELLBLADE);
      startGauntlet(world);
      const input = createInputFrame();
      for (let t = 0; t < 3600; t++) {
        input.tick = world.tick;
        botInput(world, input);
        stepWorld(world, [input]);
      }
      return hashWorld(world);
    };
    expect(run()).toBe(run());
  }, 60000);

  it('never lets more than the token limit attack one fighter at once (SPEC §6.5)', () => {
    const { world } = forge();
    for (let k = 0; k < 10; k++)
      spawnEnemy(world, Species.Husk, 1000 + (k % 5) * 50, 500 + Math.floor(k / 5) * 400);
    const input = createInputFrame();
    let most = 0;
    for (let t = 0; t < 900; t++) {
      stepWorld(world, [input]);
      world.actors.hp[world.playerActor[0]] = 100;
      const a = world.actors;
      let attacking = 0;
      for (let i = 0; i < a.highWater; i++) {
        if (a.alive[i] === 1 && a.kind[i] === ActorKind.Enemy && a.hasToken[i] === 1) attacking++;
      }
      most = Math.max(most, attacking);
    }
    expect(most).toBeGreaterThan(0);
    expect(most).toBeLessThanOrEqual(ATTACK_TOKENS);
  });

  it('A* walks around a pillar instead of into it', () => {
    const nav = new NavGrid();
    nav.build({ ...FORGE_HALL, blocks: [{ x: 1100, y: 600, w: 200, h: 240 }] }, 30);
    expect(nav.lineOfSight(900, 720, 1500, 720, true)).toBe(false);
    const out = { x: 0, y: 0 };
    expect(nav.firstWaypoint(900, 720, 1500, 720, out)).toBe(true);
    // The first waypoint leads above or below the block, not through it.
    expect(out.y <= 600 || out.y >= 840).toBe(true);
    expect(nav.lineOfSight(900, 720, out.x, out.y, true)).toBe(true);
  });

  it('the flow field leads every open cell toward the fighter', () => {
    const nav = new NavGrid();
    nav.build(FORGE_HALL, 30);
    nav.buildFlow(new Float64Array([1200]), new Float64Array([720]), 1);
    const dir = { x: 0, y: 0 };
    expect(nav.flowDirection(200, 720, dir)).toBe(true);
    expect(dir.x).toBeGreaterThan(0.5);
    expect(nav.flowDirection(2200, 200, dir)).toBe(true);
    expect(dir.x).toBeLessThan(0);
  });

  it('the Bulwark shield blocks most frontal damage; a flank gets through', () => {
    const { world, me } = forge();
    const b = spawnEnemy(world, Species.Bulwark, 1400, 720);
    const a = world.actors;
    a.aiState[b] = AiState.Approach;
    a.aim[b] = 32768; // facing -x, toward the fighter
    const spec = makeSpec();
    spec.damage = 20;
    const front = a.hp[b];
    dealHit(world, me, b, spec, 0, 0); // travelling +x: into the shield
    expect(front - a.hp[b]).toBeCloseTo(20 * 0.15, 6);
    const flank = a.hp[b];
    dealHit(world, me, b, spec, 32768, 0); // from behind
    expect(flank - a.hp[b]).toBeCloseTo(20, 6);
  });

  it('a Sparkling burst hurts the fighter and the Sparkling is gone', () => {
    const { world, me } = forge();
    const a = world.actors;
    a.x[me] = 1200;
    a.y[me] = 720;
    const s = spawnEnemy(world, Species.Sparkling, 1260, 720);
    const input = createInputFrame();
    for (let t = 0; t < 120; t++) stepWorld(world, [input]);
    expect(a.alive[s]).toBe(0);
    expect(a.hp[me]).toBeLessThan(a.maxHp[me]);
  });

  it('boons: offers are three different wired boons; picks change modifiers', () => {
    const { world, me } = forge();
    offerBoons(world, 0);
    const ids = Array.from(world.run.offers.slice(0, OFFER_SIZE));
    expect(new Set(ids).size).toBe(3);
    for (const id of ids) expect(BOONS[id].wired).toBe(true);
    world.run.offers[0] = 4; // Iron Heart: +20 max health
    takeBoon(world, 0, 0);
    expect(world.mods[Mod.MaxHp]).toBe(20);
    expect(world.actors.maxHp[me]).toBe(120);
    expect(world.mods.length).toBe(MOD_COUNT * world.playerActor.length);
  });

  it('there are 36 boons, ids match their place', () => {
    expect(BOONS.length).toBe(36);
    BOONS.forEach((b, k) => {
      expect(b.id).toBe(k);
    });
  });

  it('the Cinderhulk roars into phase 2 below 66% health and phase 3 below 33%', () => {
    const { world, me } = forge();
    const boss = spawnEnemy(world, Species.Cinderhulk, 1200, 400);
    const a = world.actors;
    const input = createInputFrame();
    for (let t = 0; t < 120; t++) stepWorld(world, [input]);
    a.hp[boss] = a.maxHp[boss] * (CINDERHULK.phases[0] - 0.01);
    for (let t = 0; t < 5; t++) stepWorld(world, [input]);
    expect(a.aiPhase[boss]).toBe(1);
    a.hp[boss] = a.maxHp[boss] * (CINDERHULK.phases[1] - 0.01);
    for (let t = 0; t < 120; t++) {
      stepWorld(world, [input]);
      a.hp[me] = 100;
    }
    expect(a.aiPhase[boss]).toBe(2);
  });

  it('the run holds still while a boon is chosen, then travels to the next room', () => {
    const world = new World({ seed: 3, arena: TRAINING_SANCTUM });
    spawnPlayerFighter(world, 0);
    startGauntlet(world);
    const input = createInputFrame();
    world.run.phase = RunPhase.Clear;
    const phase = (): number => world.run.phase;
    for (let t = 0; t < 200 && phase() !== RunPhase.Choose; t++) stepWorld(world, [input]);
    expect(world.run.phase).toBe(RunPhase.Choose);
    const tick = world.run.ticks;
    for (let t = 0; t < 30; t++) stepWorld(world, [input]);
    expect(world.run.ticks).toBe(tick);
    input.buttons = 1 << 4; // Spell2: the middle card
    stepWorld(world, [input]);
    input.buttons = 0;
    expect(world.run.picked[0]).toBe(1);
    for (let t = 0; t < 120; t++) stepWorld(world, [input]);
    expect(world.run.room).toBe(1);
  });
});
