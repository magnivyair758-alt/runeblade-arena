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
  /** A spell, skill or ultimate started its cast (actor, amount = spell id, angle = aim). */
  Cast: 6,
  /** A spell took effect (actor, amount = spell id, x/y = where, angle = aim). */
  SpellEffect: 7,
  /** An explosion (x/y, amount = radius, element). */
  Explosion: 8,
  /** A ring burst around a point (x/y, amount = radius, element): Frost Nova, Mana Burst. */
  Nova: 9,
  /** A lightning arc from x/y to x2/y2 (actor = source, target). */
  Bolt: 10,
  /** A blink from x/y to x2/y2 (actor). */
  Blink: 11,
  /** An element reaction (target, x/y, amount = reaction id). */
  Reaction: 12,
  /** A projectile ended (x/y, amount = projectile kind, element; flags Heavy if it exploded). */
  ProjectileEnd: 13,
  /** Damage over time ticked (target, amount, element). */
  Dot: 14,
  /** A status took hold on a target (target, amount = Status id). */
  Status: 15,
  /** An enemy began telegraphing an attack (actor, amount = species, x2/y2 = where it lands). */
  Windup: 16,
  /** An enemy's attack happened (actor, amount = species, x/y = where). */
  Attack: 17,
  /** A spawn mark appeared (x/y, amount = species); the enemy arrives a second later. */
  SpawnMark: 18,
  /** An enemy arrived (actor, amount = species). */
  Spawned: 19,
  /** Boss: phase change roar (actor, amount = new phase 1-2). */
  BossPhase: 20,
  /** Boss: the forge vents (actor): a window for big damage. */
  BossVent: 21,
  /** Run: phase changed (amount = RunPhase, x = room index). */
  RunPhase: 22,
  /** Run: a wave started (amount = wave number, from 1). */
  Wave: 23,
  /** Run: a boon was taken (actor = slot, amount = boon id). */
  BoonTaken: 24,
  /** A hit was blocked by a guard (actor = guard, target = attacker). */
  Blocked: 25,
  /** A parry (actor = parrier, target = attacker or projectile owner). */
  Parried: 26,
  /** Knocked into a wall (target, x/y = impact point, amount = speed). */
  WallHit: 27,
  /** Battleground: phase changed (amount = phase, x = round). */
  VersusPhase: 28,
} as const;

/** Status ids for Status events and presentation. */
export const Status = {
  Burning: 1,
  Chilled: 2,
  Frozen: 3,
  Shocked: 4,
  Wet: 5,
  Oiled: 6,
  Rooted: 7,
  Shielded: 8,
} as const;

export type SimEventTypeId = (typeof SimEventType)[keyof typeof SimEventType];

export const EventFlag = {
  Heavy: 1,
  Kill: 2,
  Stagger: 4,
  Finisher: 8,
  /** The hit came from a reaction (shatter shards, ignition blast, conduction chain). */
  Reaction: 16,
  /** Damage was absorbed by a shield. */
  Shielded: 32,
} as const;

export interface SimEvent {
  type: SimEventTypeId;
  tick: number;
  actor: number;
  target: number;
  x: number;
  y: number;
  /** Second point (bolts, blinks). */
  x2: number;
  y2: number;
  /** Element of the hit, explosion or effect (content/elements). */
  element: number;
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
        x2: 0,
        y2: 0,
        element: 0,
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
    e.x2 = 0;
    e.y2 = 0;
    e.element = 0;
    e.angle = 0;
    e.amount = 0;
    e.flags = 0;
    return e;
  }

  clear(): void {
    this.count = 0;
  }
}
