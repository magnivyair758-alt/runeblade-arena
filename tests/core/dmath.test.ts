import { describe, expect, it } from 'vitest';
import {
  ANGLE_FULL,
  ANGLE_QUARTER,
  angleDelta,
  angleToRadians,
  atan2Angle,
  atan2Det,
  cos16,
  degreesToAngle,
  sin16,
} from '../../src/core/dmath';

describe('deterministic trigonometry', () => {
  it('matches Math.sin and Math.cos to 1e-9 over the whole circle', () => {
    let worst = 0;
    for (let a = 0; a < ANGLE_FULL; a += 7) {
      const r = (a / ANGLE_FULL) * 2 * Math.PI;
      worst = Math.max(worst, Math.abs(sin16(a) - Math.sin(r)), Math.abs(cos16(a) - Math.cos(r)));
    }
    expect(worst).toBeLessThan(1e-9);
  });

  it('is exact at the cardinal directions and symmetric', () => {
    expect(sin16(0)).toBe(0);
    expect(sin16(ANGLE_QUARTER)).toBe(1);
    expect(cos16(0)).toBe(1);
    expect(sin16(ANGLE_QUARTER * 3)).toBe(-1);
    for (const a of [123, 4567, 20000, 33333]) {
      expect(sin16(-a)).toBe(-sin16(a));
      expect(sin16(a + ANGLE_FULL)).toBe(sin16(a));
    }
  });

  it('atan2 matches Math.atan2 to 1e-9 in every octant', () => {
    let worst = 0;
    for (let i = 0; i < 2000; i++) {
      const t = (i / 2000) * 2 * Math.PI;
      const x = Math.cos(t) * (1 + (i % 7));
      const y = Math.sin(t) * (1 + (i % 7));
      worst = Math.max(worst, Math.abs(atan2Det(y, x) - Math.atan2(y, x)));
    }
    expect(worst).toBeLessThan(1e-9);
    expect(atan2Det(0, 0)).toBe(0);
  });

  it('atan2Angle round-trips with sin16 and cos16', () => {
    for (let a = 0; a < ANGLE_FULL; a += 97) {
      expect(atan2Angle(sin16(a) * 500, cos16(a) * 500)).toBe(a);
    }
  });

  it('computes signed angle deltas across the wrap', () => {
    expect(angleDelta(65000, 100)).toBe(636);
    expect(angleDelta(100, 65000)).toBe(-636);
    expect(angleDelta(0, 32767)).toBe(32767);
    expect(degreesToAngle(90)).toBe(ANGLE_QUARTER);
    expect(angleToRadians(ANGLE_QUARTER)).toBeCloseTo(Math.PI / 2, 12);
  });
});
