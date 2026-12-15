import { describe, expect, it } from 'vitest';
import { TRAINING_SANCTUM } from '../../src/content/arenas';
import { msToTicks, TUNING } from '../../src/content/tuning';
import { RUNEBLADE } from '../../src/content/weapons';
import { degreesToAngle } from '../../src/core/dmath';
import { Button, createInputFrame, type InputFrame } from '../../src/core/inputFrame';
import { Action } from '../../src/sim/actors';
import { arcHitsCircle, SpatialHash } from '../../src/sim/collision';
import { EventFlag, SimEventType, type SimEvent } from '../../src/sim/events';
import { stepWorld } from '../../src/sim/step';
import { DASH_TICKS } from '../../src/sim/systems/actions';
import { spawnDummy, spawnPlayerFighter, World } from '../../src/sim/world';

const [HIT1] = RUNEBLADE.combo;

/** Fighter at (1000, 720) aiming right, dummy 70 units to its right. */
function setup(dummyDistance = 70) {
  const world = new World({ seed: 3, arena: TRAINING_SANCTUM });
  const p = spawnPlayerFighter(world, 0, 1000, 720);
  const d = spawnDummy(world, 1000 + dummyDistance, 720);
  const input = createInputFrame();
  const inputs: (InputFrame | undefined)[] = [input];
  const events: SimEvent[] = [];
  const step = (n = 1) => {
    for (let k = 0; k < n; k++) {
      stepWorld(world, inputs);
      for (let e = 0; e < world.events.count; e++) events.push({ ...world.events.items[e] });
    }
  };
  /** Holds a button for one tick, then releases it. */
  const press = (button: number) => {
    input.buttons |= button;
    step();
    input.buttons &= ~button;
  };
  return { world, a: world.actors, p, d, input, step, press, events };
}

const hits = (events: SimEvent[]) => events.filter((e) => e.type === SimEventType.Hit);

describe('arc hitbox', () => {
  const half = degreesToAngle(55);
  it('hits a circle in front within reach, misses behind and beyond reach', () => {
    expect(arcHitsCircle(0, 0, 0, 96, half, 100, 0, 26)).toBe(true);
    expect(arcHitsCircle(0, 0, 0, 96, half, 130, 0, 26)).toBe(false);
    expect(arcHitsCircle(0, 0, 0, 96, half, -60, 0, 26)).toBe(false);
  });
  it('counts a target whose edge pokes into the arc', () => {
    // Centre at 70 degrees, outside the 55-degree half-arc; a 26-unit radius at 80 units away
    // spans about 19 degrees, so its edge reaches in. A 2-unit target there does not.
    const r = 80;
    const x = Math.cos((70 * Math.PI) / 180) * r;
    const y = Math.sin((70 * Math.PI) / 180) * r;
    expect(arcHitsCircle(0, 0, 0, 96, half, x, y, 26)).toBe(true);
    expect(arcHitsCircle(0, 0, 0, 96, half, x, y, 2)).toBe(false);
  });
});

describe('spatial hash', () => {
  it('finds actors near a point and not far ones', () => {
    const world = new World({ seed: 1, arena: TRAINING_SANCTUM });
    const near = spawnDummy(world, 500, 500);
    spawnDummy(world, 1500, 1200);
    const grid = new SpatialHash(0, 0, 2400, 1440, 128);
    grid.rebuild(world.actors);
    const out = new Int32Array(16);
    const n = grid.query(520, 510, 50, 30, out);
    expect(Array.from(out.subarray(0, n))).toEqual([near]);
  });
});

describe('Runeblade combo (SPEC §5.1)', () => {
  it('comes out after its startup frames and hits once per swing', () => {
    const { a, d, step, press, events } = setup();
    press(Button.Attack);
    step(HIT1.startup - 2);
    expect(hits(events)).toHaveLength(0);
    step(10);
    expect(hits(events)).toHaveLength(1);
    expect(a.hp[d]).toBe(TUNING.dummy.hp - HIT1.damage);
  });

  it('chains a 4-hit combo with buffered presses and ends with a heavy launcher', () => {
    const { a, d, step, press, events } = setup();
    for (let n = 0; n < 4; n++) {
      press(Button.Attack);
      step(HIT1.startup + HIT1.active + 2);
    }
    step(40);
    const landed = hits(events);
    const combo = RUNEBLADE.combo.map((c) => c.damage);
    expect(landed.map((e) => e.amount)).toEqual(combo);
    expect(landed[3].flags & EventFlag.Heavy).toBeTruthy();
    expect(a.hp[d]).toBe(TUNING.dummy.hp - combo.reduce((x, y) => x + y, 0));
  });

  it('keeps a press made up to 120 ms early', () => {
    const { a, p, step, press } = setup();
    press(Button.Attack);
    step(HIT1.startup + HIT1.active - msToTicks(100));
    press(Button.Attack); // still in the first swing's active frames
    step(msToTicks(100) + 2);
    expect(a.action[p]).toBe(Action.Attack);
    expect(a.comboStep[p]).toBe(1);
  });

  it('forgets a press older than the buffer window', () => {
    const { a, p, step, press } = setup(400);
    press(Button.Attack);
    press(Button.Attack); // during startup: too early to chain
    step(HIT1.startup + HIT1.active + HIT1.recovery + 5);
    expect(a.action[p]).toBe(Action.Idle);
    expect(a.comboStep[p]).toBe(0);
    // The stale press did not start a second swing.
  });

  it('cancels recovery into a dash', () => {
    const { a, p, step, press } = setup(400);
    press(Button.Attack);
    step(HIT1.startup + HIT1.active + 1);
    press(Button.Dash);
    expect(a.action[p]).toBe(Action.Dash);
  });
});

describe('dash (SPEC Appendix A)', () => {
  it('covers 300 units in about 0.34 s and is invulnerable at first (D-034)', () => {
    const { a, p, input, step, press } = setup(400);
    input.moveY = 127;
    const y0 = a.y[p];
    press(Button.Dash);
    expect(a.invulnerable[p]).toBeGreaterThan(0);
    step(DASH_TICKS - 1);
    expect(a.y[p] - y0).toBeGreaterThan(285);
    expect(a.y[p] - y0).toBeLessThan(315);
    step(20);
    expect(a.invulnerable[p]).toBe(0);
  });

  it('turns with the stick while it flies (D-034)', () => {
    const { a, p, input, step, press } = setup(400);
    input.moveY = 127;
    const x0 = a.x[p];
    press(Button.Dash);
    step(4);
    input.moveY = 0;
    input.moveX = 127;
    step(DASH_TICKS - 6);
    expect(a.x[p] - x0).toBeGreaterThan(120);
  });

  it('cannot dash again during its cooldown', () => {
    const { a, p, step, press } = setup(600);
    press(Button.Dash);
    step(DASH_TICKS + 2);
    press(Button.Dash);
    expect(a.action[p]).not.toBe(Action.Dash);
    step(60);
    press(Button.Dash);
    expect(a.action[p]).toBe(Action.Dash);
  });
});

describe('hit-stop and poise', () => {
  it('freezes the whole game in single player', () => {
    const { world, a, p, step, press, events } = setup();
    press(Button.Attack);
    while (hits(events).length === 0) step();
    expect(world.hitStop).toBe(msToTicks(TUNING.hitStopMs.light));
    const tick = a.actionTick[p];
    step(world.hitStop);
    expect(a.actionTick[p]).toBe(tick);
    step();
    expect(a.actionTick[p]).toBe(tick + 1);
  });

  it('freezes only attacker and victim when two players are present', () => {
    const { world, a, p, step, press, events } = setup();
    const other = spawnPlayerFighter(world, 1, 1600, 720);
    press(Button.Attack);
    while (hits(events).length === 0) step();
    expect(world.hitStop).toBe(0);
    expect(a.freeze[p]).toBeGreaterThan(0);
    expect(a.freeze[other]).toBe(0);
  });

  it('knocks the target back, hardest on the finisher, and lets dummies drift home', () => {
    const { a, d, step, press } = setup();
    const x0 = a.x[d];
    press(Button.Attack);
    step(20);
    // Light knockback (140 units/s decaying at 1,800) nudges a planted dummy about 2 units.
    expect(a.x[d]).toBeGreaterThan(x0 + 1);
    for (let n = 0; n < 3; n++) {
      press(Button.Attack);
      step(HIT1.startup + HIT1.active + 2);
    }
    step(15);
    expect(a.x[d]).toBeGreaterThan(x0 + 15);
    step(60 * 3);
    expect(Math.abs(a.x[d] - x0)).toBeLessThan(1);
  });

  it('breaks poise only with a heavy hit, then regenerates it', () => {
    const { world, a, d, step, press, events } = setup();
    for (let round = 0; round < 2; round++) {
      for (let n = 0; n < 4; n++) {
        press(Button.Attack);
        step(HIT1.startup + HIT1.active + 2);
      }
      step(40);
    }
    expect(events.some((e) => e.type === SimEventType.Stagger)).toBe(true);
    step(60 * 3);
    expect(a.poise[d]).toBe(TUNING.dummy.poise);
    expect(world.tick).toBeGreaterThan(0);
  });

  it('does not hit an invulnerable target', () => {
    const { world, a, d, step, press, events } = setup();
    a.invulnerable[d] = 200;
    press(Button.Attack);
    step(30);
    expect(hits(events)).toHaveLength(0);
    expect(world.hitStop).toBe(0);
  });
});
