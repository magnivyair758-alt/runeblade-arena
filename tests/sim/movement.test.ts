import { describe, expect, it } from 'vitest';
import { TRAINING_SANCTUM } from '../../src/content/arenas';
import { TUNING } from '../../src/content/tuning';
import { createInputFrame, type InputFrame } from '../../src/core/inputFrame';
import { stepWorld } from '../../src/sim/step';
import { spawnPlayerFighter, World } from '../../src/sim/world';

function setup() {
  const world = new World({ seed: 1, arena: TRAINING_SANCTUM });
  const index = spawnPlayerFighter(world, 0);
  const input = createInputFrame();
  const inputs: (InputFrame | undefined)[] = [input];
  const a = world.actors;
  const speed = () => Math.hypot(a.vx[index], a.vy[index]);
  return { world, index, input, inputs, a, speed };
}

describe('fighter movement', () => {
  it('spawns player 1 at the first spawn point', () => {
    const { a, index } = setup();
    expect(index).toBe(0);
    expect(a.x[index]).toBe(TRAINING_SANCTUM.spawns[0].x);
    expect(a.y[index]).toBe(TRAINING_SANCTUM.spawns[0].y);
  });

  it('reaches top speed in about 0.11 s and never exceeds it', () => {
    const { world, input, inputs, speed } = setup();
    input.moveX = 127;
    let ticksToTop = -1;
    for (let t = 0; t < 60; t++) {
      stepWorld(world, inputs);
      expect(speed()).toBeLessThanOrEqual(TUNING.fighter.moveSpeed + 1e-9);
      if (ticksToTop < 0 && speed() >= TUNING.fighter.moveSpeed - 1e-9) ticksToTop = t + 1;
    }
    // 260 / 2400 s = 0.108 s = 6.5 ticks
    expect(ticksToTop).toBe(7);
  });

  it('moves diagonally at the same top speed', () => {
    const { world, input, inputs, speed } = setup();
    input.moveX = 127;
    input.moveY = 127;
    for (let t = 0; t < 30; t++) stepWorld(world, inputs);
    expect(speed()).toBeCloseTo(TUNING.fighter.moveSpeed, 6);
  });

  it('scales speed with analog stick travel', () => {
    const { world, input, inputs, speed } = setup();
    input.moveY = -64;
    for (let t = 0; t < 30; t++) stepWorld(world, inputs);
    expect(speed()).toBeCloseTo((TUNING.fighter.moveSpeed * 64) / 127, 6);
  });

  it('stops within 0.15 s of releasing the stick', () => {
    const { world, input, inputs, speed } = setup();
    input.moveX = 127;
    for (let t = 0; t < 30; t++) stepWorld(world, inputs);
    input.moveX = 0;
    for (let t = 0; t < 8; t++) stepWorld(world, inputs);
    expect(speed()).toBe(0);
  });

  it('keeps the fighter inside the arena walls', () => {
    const { world, input, inputs, a, index } = setup();
    input.moveX = -127;
    input.moveY = -127;
    for (let t = 0; t < 60 * 10; t++) stepWorld(world, inputs);
    expect(a.x[index]).toBe(TUNING.fighter.radius);
    expect(a.y[index]).toBe(TUNING.fighter.radius);
    expect(a.vx[index]).toBe(0);
    expect(a.vy[index]).toBe(0);
  });

  it('turns to face the aim angle', () => {
    const { world, input, inputs, a, index } = setup();
    input.aim = 40000;
    stepWorld(world, inputs);
    expect(a.aim[index]).toBe(40000);
    expect(world.tick).toBe(1);
  });
});
