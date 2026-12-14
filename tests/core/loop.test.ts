import { describe, expect, it } from 'vitest';
import { FixedStepLoop } from '../../src/core/loop';

const STEP = 1000 / 60;

function makeLoop(maxCatchUpTicks = 5) {
  const state = { ticks: 0, renders: 0, lastAlpha: -1 };
  const loop = new FixedStepLoop({
    stepMs: STEP,
    maxCatchUpTicks,
    onTick: () => {
      state.ticks++;
    },
    onRender: (alpha) => {
      state.renders++;
      state.lastAlpha = alpha;
    },
  });
  return { loop, state };
}

describe('FixedStepLoop', () => {
  it('runs one tick per frame at 60 Hz', () => {
    const { loop, state } = makeLoop();
    let t = 1000;
    loop.advance(t);
    for (let i = 0; i < 120; i++) {
      t += STEP;
      loop.advance(t);
    }
    expect(state.ticks).toBe(120);
    expect(state.renders).toBe(121);
  });

  it('runs 60 ticks per second at 144 Hz and interpolates in between', () => {
    const { loop, state } = makeLoop();
    let t = 0;
    loop.advance(t);
    const alphas = new Set<number>();
    for (let i = 0; i < 144; i++) {
      t += 1000 / 144;
      loop.advance(t);
      alphas.add(Math.round(state.lastAlpha * 100));
    }
    expect(state.ticks).toBeGreaterThanOrEqual(59);
    expect(state.ticks).toBeLessThanOrEqual(60);
    expect(state.renders).toBe(145);
    expect(alphas.size).toBeGreaterThan(5);
    expect(state.lastAlpha).toBeGreaterThanOrEqual(0);
    expect(state.lastAlpha).toBeLessThan(1);
  });

  it('catches up at most 5 ticks after a stall and drops the rest', () => {
    const { loop, state } = makeLoop();
    loop.advance(0);
    const report = loop.advance(2000);
    expect(report.ticks).toBe(5);
    expect(state.ticks).toBe(5);
    expect(report.droppedMs).toBeGreaterThan(1900);
    expect(loop.alpha).toBeLessThan(1);
  });

  it('caps rendering at 60 fps on a 120 Hz display without losing ticks', () => {
    const { loop, state } = makeLoop();
    loop.maxFps = 60;
    let t = 0;
    loop.advance(t);
    for (let i = 0; i < 240; i++) {
      t += 1000 / 120;
      loop.advance(t);
    }
    expect(state.renders).toBeGreaterThanOrEqual(119);
    expect(state.renders).toBeLessThanOrEqual(122);
    expect(state.ticks).toBeGreaterThanOrEqual(119);
    expect(state.ticks).toBeLessThanOrEqual(120);
  });

  it('gives about 60 fps on a 90 Hz display with a 60 cap', () => {
    const { loop, state } = makeLoop();
    loop.maxFps = 60;
    let t = 0;
    loop.advance(t);
    for (let i = 0; i < 270; i++) {
      t += 1000 / 90;
      loop.advance(t);
    }
    expect(state.renders).toBeGreaterThanOrEqual(175);
    expect(state.renders).toBeLessThanOrEqual(185);
  });

  it('slows the simulation with timeScale', () => {
    const { loop, state } = makeLoop();
    loop.timeScale = 0.5;
    let t = 0;
    loop.advance(t);
    for (let i = 0; i < 120; i++) {
      t += STEP;
      loop.advance(t);
    }
    expect(state.ticks).toBe(60);
  });

  it('forgets elapsed time after reset', () => {
    const { loop, state } = makeLoop();
    loop.advance(0);
    loop.reset();
    loop.advance(60_000);
    expect(state.ticks).toBe(0);
    loop.advance(60_000 + STEP);
    expect(state.ticks).toBe(1);
  });
});
