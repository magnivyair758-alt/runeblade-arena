import { describe, expect, it } from 'vitest';
import { Element, type ElementId } from '../../src/content/elements';
import { ELEMENTALIST, SPELLBLADE, STORMCALLER } from '../../src/content/loadouts';
import { Reaction, REACTION, type ReactionId } from '../../src/content/statuses';
import { TRAINING_SANCTUM } from '../../src/content/arenas';
import { Button } from '../../src/core/inputFrame';
import type { ActorStore } from '../../src/sim/actors';
import { SimEventType } from '../../src/sim/events';
import { dealHit, makeSpec } from '../../src/sim/systems/damage';
import { TICKS } from '../../src/sim/systems/reactions';
import { ZoneKind } from '../../src/sim/zones';
import { reactions, rig, run, tap } from './helpers';

type Setup = Partial<Record<'burning' | 'frozen' | 'wet' | 'oiled', number>>;

interface Row {
  name: string;
  setup: Setup;
  element: ElementId;
  heavy: boolean;
  reaction: ReactionId | 0;
  /** Health the target loses, for a 10-damage hit. */
  damage: number;
  after: (a: ActorStore, t: number) => boolean;
}

const ROWS: Row[] = [
  {
    name: 'Fire on Oiled: Ignition blast',
    setup: { oiled: 100 },
    element: Element.Fire,
    heavy: false,
    reaction: Reaction.Ignition,
    damage: 10 + REACTION.ignition.damage,
    after: (a, t) => a.oiled[t] === 0 && a.burning[t] > 0,
  },
  {
    name: 'Storm on Wet: Conduction x1.5',
    setup: { wet: 100 },
    element: Element.Storm,
    heavy: false,
    reaction: Reaction.Conduction,
    damage: 15,
    after: (a, t) => a.stunned[t] > 0,
  },
  {
    name: 'Fire on Frozen: Steam burst',
    setup: { frozen: 60 },
    element: Element.Fire,
    heavy: false,
    reaction: Reaction.Steam,
    damage: 10,
    after: (a, t) => a.frozen[t] === 0 && a.burning[t] === 0,
  },
  {
    name: 'Heavy physical on Frozen: Shatter +50%',
    setup: { frozen: 60 },
    element: Element.Physical,
    heavy: true,
    reaction: Reaction.Shatter,
    damage: 15,
    after: (a, t) => a.frozen[t] === 0,
  },
  {
    name: 'Light physical on Frozen: no reaction',
    setup: { frozen: 60 },
    element: Element.Physical,
    heavy: false,
    reaction: 0,
    damage: 10,
    after: (a, t) => a.frozen[t] === 60,
  },
  {
    name: 'Tide on Burning: Douse',
    setup: { burning: 100 },
    element: Element.Tide,
    heavy: false,
    reaction: Reaction.Douse,
    damage: 10,
    after: (a, t) => a.burning[t] === 0 && a.wet[t] > 0,
  },
  {
    name: 'Frost on Wet: Flash freeze',
    setup: { wet: 100 },
    element: Element.Frost,
    heavy: false,
    reaction: Reaction.FlashFreeze,
    damage: 10,
    after: (a, t) => a.wet[t] === 0 && a.frozen[t] === TICKS.frozen,
  },
  {
    name: 'Storm on Oiled: Spark sets Burning, no explosion',
    setup: { oiled: 100 },
    element: Element.Storm,
    heavy: false,
    reaction: Reaction.Spark,
    damage: 10,
    after: (a, t) => a.burning[t] > 0,
  },
  {
    name: 'Fire on Wet: no burn, the water is used up',
    setup: { wet: 100 },
    element: Element.Fire,
    heavy: false,
    reaction: 0,
    damage: 10,
    after: (a, t) => a.burning[t] === 0 && a.wet[t] === 0,
  },
];

describe('reaction table (SPEC §4.6)', () => {
  it.each(ROWS)('$name', (row) => {
    const r = rig({ dummies: [[1400, 720]] });
    const a = r.world.actors;
    const t = 1;
    for (const [key, ticks] of Object.entries(row.setup)) a[key as keyof Setup][t] = ticks;
    r.world.grid.rebuild(a);
    const spec = makeSpec();
    spec.damage = 10;
    spec.element = row.element;
    spec.heavy = row.heavy;
    spec.stacks = row.element === Element.Frost ? 1 : 0;
    const before = a.hp[t];
    dealHit(r.world, r.fighter, t, spec, 0, 0);
    const events = r.world.events.items.slice(0, r.world.events.count);
    const fired = events.filter((e) => e.type === SimEventType.Reaction).map((e) => e.amount);
    expect(fired).toEqual(row.reaction ? [row.reaction] : []);
    expect(before - a.hp[t]).toBeCloseTo(row.damage, 6);
    expect(row.after(a, t)).toBe(true);
  });

  it('Steam burst leaves a cloud that burns 2 per second for 3 seconds', () => {
    const r = rig({ dummies: [[1400, 720]] });
    const a = r.world.actors;
    a.frozen[1] = 60;
    r.world.grid.rebuild(a);
    const spec = makeSpec();
    spec.damage = 10;
    spec.element = Element.Fire;
    dealHit(r.world, r.fighter, 1, spec, 0, 0);
    const zs = r.world.zones;
    expect(Array.from({ length: zs.highWater }, (_, z) => zs.kind[z])).toContain(ZoneKind.Steam);
    const hp = a.hp[1];
    run(r, 60);
    expect(hp - a.hp[1]).toBeCloseTo(REACTION.steam.dps, 6);
  });

  it('Conduction chains to every Wet target within 160 units, and only those', () => {
    const r = rig({
      dummies: [
        [1400, 720],
        [1400, 860],
        [1400, 1000],
        [1250, 600],
      ],
    });
    const a = r.world.actors;
    for (const t of [1, 2, 3]) a.wet[t] = 200;
    r.world.grid.rebuild(a);
    const spec = makeSpec();
    spec.damage = 10;
    spec.element = Element.Storm;
    dealHit(r.world, r.fighter, 1, spec, 0, 0);
    // 1 is struck; 2 is 140 away and wet; 3 is 140 beyond 2 and wet; 4 is near but dry.
    expect(a.maxHp[2] - a.hp[2]).toBeCloseTo(15, 6);
    expect(a.maxHp[3] - a.hp[3]).toBeCloseTo(15, 6);
    expect(a.hp[4]).toBe(a.maxHp[4]);
  });

  it('Shatter throws shards at nearby targets for 10', () => {
    const r = rig({
      dummies: [
        [1400, 720],
        [1480, 720],
      ],
    });
    const a = r.world.actors;
    a.frozen[1] = 60;
    r.world.grid.rebuild(a);
    const spec = makeSpec();
    spec.damage = 24;
    spec.heavy = true;
    dealHit(r.world, r.fighter, 1, spec, 0, 0);
    expect(a.maxHp[2] - a.hp[2]).toBeCloseTo(REACTION.shatter.shardDamage, 6);
  });
});

describe('every reaction can be triggered in Training (SPEC Phase 2)', () => {
  const sanctum = TRAINING_SANCTUM;

  it('Ignition: a Fireball into the dummy standing in oil', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: ELEMENTALIST, at: [940, 470] });
    run(r, 2);
    tap(r, Button.Spell1, 640, 470);
    run(r, 60);
    expect(reactions(r)).toContain(Reaction.Ignition);
  });

  it('Spark: Chain Lightning on the oiled dummy', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: STORMCALLER, at: [900, 470] });
    run(r, 2);
    tap(r, Button.Spell1, 640, 470);
    run(r, 20);
    expect(reactions(r)).toContain(Reaction.Spark);
  });

  it('Wildfire: a Fireball into the grass', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: ELEMENTALIST, at: [1000, 820] });
    tap(r, Button.Spell1, 700, 1045);
    run(r, 60);
    expect(reactions(r)).toContain(Reaction.Wildfire);
    // The fire spreads along the trail.
    const zs = r.world.zones;
    const burning = Array.from({ length: zs.highWater }, (_, z) => z).filter(
      (z) => zs.kind[z] === ZoneKind.Grass && zs.state[z] !== 0,
    );
    expect(burning.length).toBeGreaterThanOrEqual(4);
  });

  it('Conduction: Tidal Wave, then Chain Lightning', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: STORMCALLER });
    tap(r, Button.Spell2, 1500, 720);
    run(r, 50);
    tap(r, Button.Spell1, 1500, 720);
    run(r, 20);
    expect(reactions(r)).toContain(Reaction.Conduction);
  });

  it('Flash freeze: Tidal Wave, then Ice Shards', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: ELEMENTALIST });
    tap(r, Button.Spell3, 1500, 720);
    run(r, 50);
    tap(r, Button.Spell2, 1500, 720);
    run(r, 30);
    expect(reactions(r)).toContain(Reaction.FlashFreeze);
  });

  it('Douse: Fireball, then Tidal Wave', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: ELEMENTALIST });
    tap(r, Button.Spell1, 1500, 720);
    run(r, 40);
    tap(r, Button.Spell3, 1500, 720);
    run(r, 50);
    expect(reactions(r)).toContain(Reaction.Douse);
  });

  it('Steam burst: three Ice Shards point-blank freeze, then a Fireball', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: ELEMENTALIST, at: [1400, 720] });
    tap(r, Button.Spell2, 1500, 720);
    run(r, 14);
    expect(r.world.actors.frozen[1]).toBeGreaterThan(0);
    tap(r, Button.Spell1, 1500, 720);
    run(r, 30);
    expect(reactions(r)).toContain(Reaction.Steam);
  });

  it('Shatter: Frost Nova and a shard freeze, the third sword hit shatters (Spellblade)', () => {
    const r = rig({ arena: sanctum, arenaDummies: true, loadout: SPELLBLADE, at: [1440, 720] });
    tap(r, Button.Spell3, 1500, 720);
    run(r, 9);
    tap(r, Button.Spell1, 1500, 720);
    run(r, 10);
    expect(r.world.actors.frozen[1]).toBeGreaterThan(0);
    for (let k = 0; k < 3; k++) {
      tap(r, Button.Attack, r.world.actors.x[1], r.world.actors.y[1]);
      run(r, 21);
    }
    run(r, 10);
    expect(reactions(r)).toContain(Reaction.Shatter);
  });
});
