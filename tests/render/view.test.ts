import { describe, expect, it } from 'vitest';
import { TRAINING_SANCTUM } from '../../src/content/arenas';
import { Camera, smoothDamp } from '../../src/render/camera';
import { InterpolationBuffer } from '../../src/render/interpolation';
import { createViewportFit, fitView } from '../../src/render/viewport';
import { spawnPlayerFighter, World } from '../../src/sim/world';

describe('viewport fit (SPEC §7.1)', () => {
  it('shows exactly the 1920x1080 view on a 16:9 screen', () => {
    const fit = fitView(1280, 720, 1920, 1080, createViewportFit());
    expect(fit.scale).toBeCloseTo(2 / 3, 12);
    expect([fit.viewX, fit.viewY, fit.viewW, fit.viewH]).toEqual([0, 0, 1280, 720]);
  });

  it('turns extra width into side borders on a 20:9 phone, not extra world', () => {
    const fit = fitView(915, 412, 1920, 1080, createViewportFit());
    expect(fit.viewH).toBeCloseTo(412, 9);
    expect(fit.viewW / fit.scale).toBeCloseTo(1920, 9);
    expect(fit.viewX).toBeGreaterThan(0);
    expect(fit.viewX * 2 + fit.viewW).toBeCloseTo(915, 9);
  });

  it('turns extra height into top and bottom borders on a 4:3 tablet', () => {
    const fit = fitView(1024, 768, 1920, 1080, createViewportFit());
    expect(fit.viewW).toBeCloseTo(1024, 9);
    expect(fit.viewY).toBeGreaterThan(0);
    expect(fit.viewH / fit.scale).toBeCloseTo(1080, 9);
  });
});

describe('camera', () => {
  it('settles on the target without overshooting', () => {
    const state = { v: 0 };
    let x = 0;
    let max = 0;
    for (let i = 0; i < 240; i++) {
      x = smoothDamp(x, 100, state, 9, 1 / 60);
      max = Math.max(max, x);
    }
    expect(x).toBeCloseTo(100, 3);
    expect(max).toBeLessThanOrEqual(100 + 1e-9);
  });

  it('keeps the view inside the limits and centres small arenas', () => {
    const cam = new Camera();
    cam.setLimits(-96, -96, 2496, 1536, 1920, 1080);
    cam.snap(0, 0);
    expect([cam.x, cam.y]).toEqual([864, 444]);
    cam.setLimits(0, 0, 1000, 500, 1920, 1080);
    cam.snap(0, 0);
    expect([cam.x, cam.y]).toEqual([500, 250]);
  });
});

describe('interpolation', () => {
  it('blends between the previous and current tick, snapping new actors', () => {
    const world = new World({ seed: 1, arena: TRAINING_SANCTUM });
    const buffer = new InterpolationBuffer(world.actors.capacity);
    const i = spawnPlayerFighter(world, 0, 100, 200);
    // Not captured yet: a freshly spawned actor is drawn where it is.
    expect(buffer.x(world.actors, i, 0.5)).toBe(100);
    buffer.capture(world.actors);
    world.actors.x[i] = 110;
    world.actors.y[i] = 180;
    expect(buffer.x(world.actors, i, 0.5)).toBe(105);
    expect(buffer.y(world.actors, i, 0.25)).toBe(195);
  });
});
