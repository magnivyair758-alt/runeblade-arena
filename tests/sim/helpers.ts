import { TRAINING_SANCTUM, type ArenaDef } from '../../src/content/arenas';
import type { Loadout } from '../../src/content/loadouts';
import { createInputFrame, type InputFrame } from '../../src/core/inputFrame';
import { atan2Angle } from '../../src/core/dmath';
import { SimEventType, type SimEvent } from '../../src/sim/events';
import { stepWorld } from '../../src/sim/step';
import {
  setLoadout,
  spawnArenaDummies,
  spawnDummy,
  spawnPlayerFighter,
  World,
} from '../../src/sim/world';

/** The Training arena with nothing on the floor. */
export const EMPTY_ARENA: ArenaDef = { ...TRAINING_SANCTUM, props: [], dummies: [] };

export interface Rig {
  world: World;
  fighter: number;
  input: InputFrame;
  /** Every event seen so far (copied). */
  log: SimEvent[];
}

export function rig(options: {
  arena?: ArenaDef;
  loadout?: Loadout;
  at?: [number, number];
  dummies?: [number, number][];
  arenaDummies?: boolean;
}): Rig {
  const world = new World({ seed: 7, arena: options.arena ?? EMPTY_ARENA, training: true });
  const at = options.at ?? [1200, 720];
  const fighter = spawnPlayerFighter(world, 0, at[0], at[1]);
  if (options.arenaDummies) spawnArenaDummies(world);
  for (const [x, y] of options.dummies ?? []) spawnDummy(world, x, y);
  if (options.loadout) setLoadout(world, 0, options.loadout);
  return { world, fighter, input: createInputFrame(), log: [] };
}

export function run(r: Rig, ticks: number): void {
  for (let k = 0; k < ticks; k++) {
    r.input.tick = r.world.tick;
    stepWorld(r.world, [r.input]);
    for (let e = 0; e < r.world.events.count; e++) r.log.push({ ...r.world.events.items[e] });
  }
}

/** Aims at a point and taps a button for one tick, then lets go. */
export function tap(r: Rig, button: number, x: number, y: number, holdTicks = 1): void {
  const a = r.world.actors;
  r.input.aim = atan2Angle(y - a.y[r.fighter], x - a.x[r.fighter]);
  r.input.buttons = button;
  run(r, holdTicks);
  r.input.buttons = 0;
}

export function reactions(r: Rig): number[] {
  return r.log.filter((e) => e.type === SimEventType.Reaction).map((e) => e.amount);
}
