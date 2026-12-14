/**
 * Simulation events (SPEC §14.2 invariant 3): the sim records what happened this tick; render,
 * audio and haptics read the queue after the tick. Records are preallocated and reused, so
 * emitting allocates nothing.
 */

export const SimEventType = {
  /** An attack's hitbox came out (actor, angle = swing direction, amount = combo step). */
  Swing: 1,
  /** A hit landed (actor = attacker, target, x/y = impact point, angle = hit direction). */
  Hit: 2,
  /** A dash started (actor, angle = direction). */
  DashStart: 3,
  /** A target's poise broke (target). */
  Stagger: 4,
  /** A target ran out of health (target); training dummies reform at once. */
  Break: 5,
} as const;

export type SimEventTypeId = (typeof SimEventType)[keyof typeof SimEventType];

export const EventFlag = {
  Heavy: 1,
  Kill: 2,
  Stagger: 4,
  Finisher: 8,
} as const;

export interface SimEvent {
  type: SimEventTypeId;
  tick: number;
  actor: number;
  target: number;
  x: number;
  y: number;
  /** Direction in angle units. */
  angle: number;
  /** Damage, combo step or other amount. */
  amount: number;
  flags: number;
}

export class SimEventQueue {
  readonly items: SimEvent[] = [];
  count = 0;

  constructor(capacity: number) {
    for (let i = 0; i < capacity; i++) {
      this.items.push({
        type: 1,
        tick: 0,
        actor: -1,
        target: -1,
        x: 0,
        y: 0,
        angle: 0,
        amount: 0,
        flags: 0,
      });
    }
  }

  /** Takes the next record; when the queue is full the last record is overwritten. */
  push(type: SimEventTypeId, tick: number, actor: number): SimEvent {
    const index = this.count < this.items.length ? this.count++ : this.items.length - 1;
    const e = this.items[index];
    e.type = type;
    e.tick = tick;
    e.actor = actor;
    e.target = -1;
    e.x = 0;
    e.y = 0;
    e.angle = 0;
    e.amount = 0;
    e.flags = 0;
    return e;
  }

  clear(): void {
    this.count = 0;
  }
}
