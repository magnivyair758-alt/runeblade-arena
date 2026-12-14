import { describe, expect, it } from 'vitest';
import { dailySeed, hashString32, Rng } from '../../src/core/rng';

describe('Rng', () => {
  it('repeats the same sequence for the same seed', () => {
    const a = new Rng(42);
    const b = new Rng(42);
    for (let i = 0; i < 1000; i++) expect(a.nextU32()).toBe(b.nextU32());
  });

  it('gives different sequences for different seeds', () => {
    const a = new Rng(1);
    const b = new Rng(2);
    let same = 0;
    for (let i = 0; i < 100; i++) if (a.nextU32() === b.nextU32()) same++;
    expect(same).toBeLessThan(3);
  });

  it('keeps float() in [0, 1) with a sane mean and spread', () => {
    const rng = new Rng(7);
    let sum = 0;
    const buckets = new Array<number>(10).fill(0);
    const n = 100_000;
    for (let i = 0; i < n; i++) {
      const f = rng.float();
      expect(f).toBeGreaterThanOrEqual(0);
      expect(f).toBeLessThan(1);
      sum += f;
      buckets[Math.floor(f * 10)] += 1;
    }
    expect(sum / n).toBeGreaterThan(0.49);
    expect(sum / n).toBeLessThan(0.51);
    for (const count of buckets) expect(Math.abs(count - n / 10)).toBeLessThan(n / 100);
  });

  it('keeps int() and range() inside their bounds', () => {
    const rng = new Rng(9);
    for (let i = 0; i < 10_000; i++) {
      const k = rng.int(6);
      expect(Number.isInteger(k)).toBe(true);
      expect(k).toBeGreaterThanOrEqual(0);
      expect(k).toBeLessThan(6);
      const r = rng.range(-5, 5);
      expect(r).toBeGreaterThanOrEqual(-5);
      expect(r).toBeLessThan(5);
    }
  });

  it('saves and restores its state exactly', () => {
    const rng = new Rng(123);
    for (let i = 0; i < 17; i++) rng.nextU32();
    const saved = rng.getState();
    const expected = [rng.nextU32(), rng.nextU32(), rng.nextU32()];
    rng.setState(saved);
    expect([rng.nextU32(), rng.nextU32(), rng.nextU32()]).toEqual(expected);
  });

  it('hashes strings and dates into stable seeds', () => {
    expect(hashString32('')).toBe(0x811c9dc5);
    expect(hashString32('rune')).toBe(hashString32('rune'));
    expect(hashString32('rune')).not.toBe(hashString32('runf'));
    expect(dailySeed(2026, 12, 14)).toBe(dailySeed(2026, 12, 14));
    expect(dailySeed(2026, 12, 14)).not.toBe(dailySeed(2026, 12, 15));
  });
});
