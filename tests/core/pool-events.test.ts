import { describe, expect, it } from 'vitest';
import { EventBus } from '../../src/core/events';
import { Pool } from '../../src/core/pool';

describe('Pool', () => {
  it('reuses released objects and resets them', () => {
    const pool = new Pool(
      () => ({ value: 0 }),
      (o) => {
        o.value = 0;
      },
      2,
    );
    expect(pool.available).toBe(2);
    const a = pool.acquire();
    a.value = 5;
    pool.release(a);
    const b = pool.acquire();
    expect(b).toBe(a);
    expect(b.value).toBe(0);
    pool.acquire();
    pool.acquire();
    expect(pool.totalCreated).toBe(3);
  });
});

interface TestEvents {
  hit: { damage: number };
  defeat: { id: number };
}

describe('EventBus', () => {
  it('delivers typed payloads to subscribers', () => {
    const bus = new EventBus<TestEvents>();
    const seen: number[] = [];
    bus.on('hit', (e) => seen.push(e.damage));
    bus.emit('hit', { damage: 14 });
    bus.emit('defeat', { id: 1 });
    expect(seen).toEqual([14]);
  });

  it('unsubscribes, even from inside a handler', () => {
    const bus = new EventBus<TestEvents>();
    const seen: string[] = [];
    const offA = bus.on('hit', () => {
      seen.push('a');
      offA();
    });
    bus.on('hit', () => seen.push('b'));
    bus.emit('hit', { damage: 1 });
    bus.emit('hit', { damage: 1 });
    expect(seen).toEqual(['a', 'b', 'b']);
    expect(bus.count('hit')).toBe(1);
  });
});
