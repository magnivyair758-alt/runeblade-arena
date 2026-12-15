/**
 * Spell effects (SPEC §5.2, §5.3): what each kind of spell does on the tick its cast completes,
 * plus Blade Tempest's orbiting blades.
 */

import { ACTOR_CAPACITY } from '../../config/constants';
import type { ElementId } from '../../content/elements';
import type {
  BlinkSpell,
  ChainSpell,
  NovaSpell,
  ProjectileSpell,
  SpellDef,
  TempestSpell,
  WaveSpell,
} from '../../content/spells';
import { secondsToTicks, TUNING } from '../../content/tuning';
import { atan2Angle, cos16, degreesToAngle, sin16 } from '../../core/dmath';
import { AXIS_MAX, type InputFrame } from '../../core/inputFrame';
import { SimEventType } from '../events';
import { ProjectileFlag } from '../projectiles';
import type { World } from '../world';
import { Mod } from '../../content/boons';
import { dealArea, dealHit, HIT_STOP, HitKind, hostile, makeSpec, mod, slotOf } from './damage';

const spec = makeSpec();
const candidates = new Int32Array(ACTOR_CAPACITY);
const chainMark = new Uint32Array(ACTOR_CAPACITY);
let chainStamp = 0;

const shot = {
  kind: 0,
  owner: 0,
  team: 0,
  element: 0 as ElementId,
  x: 0,
  y: 0,
  vx: 0,
  vy: 0,
  radius: 0,
  life: 0,
  damage: 0,
  knockback: 0,
  explodeRadius: 0,
  stacks: 0,
  halfWidth: 0,
  flags: 0,
};

/** Fires one projectile from actor i along `angle`. */
export function launch(
  world: World,
  i: number,
  kind: number,
  element: ElementId,
  angle: number,
  speed: number,
  radius: number,
  range: number,
  damage: number,
  knockback: number,
): typeof shot {
  const a = world.actors;
  const nx = cos16(angle);
  const ny = sin16(angle);
  const offset = a.radius[i] + radius + 4;
  shot.kind = kind;
  shot.owner = i;
  shot.team = a.team[i];
  shot.element = element;
  shot.x = a.x[i] + nx * offset;
  shot.y = a.y[i] + ny * offset;
  shot.vx = nx * speed;
  shot.vy = ny * speed;
  shot.radius = radius;
  shot.life = Math.max(1, Math.round((range / speed) * TUNING.simHz));
  shot.damage = damage;
  shot.knockback = knockback;
  shot.explodeRadius = 0;
  shot.stacks = 0;
  shot.halfWidth = 0;
  shot.flags = 0;
  return shot;
}

function projectileSpell(world: World, i: number, s: ProjectileSpell, aim: number): void {
  const step = s.count > 1 ? degreesToAngle(s.spreadDeg) / (s.count - 1) : 0;
  for (let k = 0; k < s.count; k++) {
    const angle = (aim + Math.round((k - (s.count - 1) / 2) * step)) & 0xffff;
    const p = launch(
      world,
      i,
      s.id,
      s.element,
      angle,
      s.speed,
      s.radius,
      s.range,
      s.damage,
      s.knockback,
    );
    const slot = slotOf(world, i);
    p.explodeRadius = s.explodeRadius * (1 + mod(world, slot, Mod.ExplosionRadius));
    p.stacks = s.stacks > 0 ? s.stacks + mod(world, slot, Mod.FrostStacks) : 0;
    world.projectiles.spawn(p);
  }
}

function nova(world: World, i: number, s: NovaSpell): void {
  const a = world.actors;
  spec.damage = s.damage;
  spec.element = s.element;
  spec.knockback = s.knockback;
  spec.poise = 8;
  spec.heavy = false;
  spec.stop = HIT_STOP.light;
  spec.stacks = s.stacks > 0 ? s.stacks + mod(world, slotOf(world, i), Mod.FrostStacks) : 0;
  spec.flags = 0;
  spec.kind = HitKind.Spell;
  const e = world.events.push(SimEventType.Nova, world.tick, i);
  e.x = a.x[i];
  e.y = a.y[i];
  e.amount = s.radius;
  e.element = s.element;
  dealArea(world, i, a.x[i], a.y[i], s.radius, spec, 0, -1);
}

function bolt(
  world: World,
  i: number,
  target: number,
  x: number,
  y: number,
  x2: number,
  y2: number,
): void {
  const e = world.events.push(SimEventType.Bolt, world.tick, i);
  e.target = target;
  e.x = x;
  e.y = y;
  e.x2 = x2;
  e.y2 = y2;
  e.element = 3;
}

/** The nearest hostile, unmarked actor within `range` of (x, y), inside the cone if coneHalf > 0. */
function nearest(
  world: World,
  i: number,
  x: number,
  y: number,
  range: number,
  aim: number,
  coneHalf: number,
): number {
  const a = world.actors;
  const n = world.grid.query(x, y, range, 64, candidates);
  let best = -1;
  let bestD = range * range;
  for (let k = 0; k < n; k++) {
    const t = candidates[k];
    if (t === i || a.alive[t] !== 1 || chainMark[t] === chainStamp || !hostile(world, i, t))
      continue;
    const dx = a.x[t] - x;
    const dy = a.y[t] - y;
    const d = dx * dx + dy * dy;
    if (d > bestD) continue;
    if (coneHalf > 0) {
      const off = Math.abs(((((atan2Angle(dy, dx) - aim) & 0xffff) + 32768) & 0xffff) - 32768);
      if (off > coneHalf) continue;
    }
    best = t;
    bestD = d;
  }
  return best;
}

function chain(world: World, i: number, s: ChainSpell, aim: number): void {
  const a = world.actors;
  chainStamp++;
  let target = nearest(world, i, a.x[i], a.y[i], s.range, aim, degreesToAngle(s.coneDeg));
  if (target < 0) {
    // Nothing in reach: the bolt cracks into the ground at full range.
    bolt(
      world,
      i,
      -1,
      a.x[i],
      a.y[i],
      a.x[i] + cos16(aim) * s.range,
      a.y[i] + sin16(aim) * s.range,
    );
    return;
  }
  spec.damage = s.damage;
  spec.element = s.element;
  spec.knockback = 0;
  spec.poise = 6;
  spec.heavy = false;
  spec.stop = HIT_STOP.light;
  spec.stacks = 0;
  spec.flags = 0;
  spec.kind = HitKind.Spell;
  let fromX = a.x[i];
  let fromY = a.y[i];
  const jumps = s.jumps + mod(world, slotOf(world, i), Mod.ChainJumps);
  for (let jump = 0; jump <= jumps && target >= 0; jump++) {
    chainMark[target] = chainStamp;
    const tx = a.x[target];
    const ty = a.y[target];
    bolt(world, i, target, fromX, fromY, tx, ty);
    dealHit(world, i, target, spec, atan2Angle(ty - fromY, tx - fromX), 0);
    fromX = tx;
    fromY = ty;
    target = nearest(world, i, tx, ty, s.jumpRadius, 0, 0);
  }
}

function blink(
  world: World,
  i: number,
  s: BlinkSpell,
  aim: number,
  input: InputFrame | undefined,
): void {
  const a = world.actors;
  let dx = input ? input.moveX / AXIS_MAX : 0;
  let dy = input ? input.moveY / AXIS_MAX : 0;
  const len = Math.sqrt(dx * dx + dy * dy);
  if (len > 0.2) {
    dx /= len;
    dy /= len;
  } else {
    dx = cos16(aim);
    dy = sin16(aim);
  }
  const r = a.radius[i];
  const x = Math.min(world.arena.width - r, Math.max(r, a.x[i] + dx * s.distance));
  const y = Math.min(world.arena.height - r, Math.max(r, a.y[i] + dy * s.distance));
  const e = world.events.push(SimEventType.Blink, world.tick, i);
  e.x = a.x[i];
  e.y = a.y[i];
  e.x2 = x;
  e.y2 = y;
  e.angle = atan2Angle(dy, dx);
  a.x[i] = x;
  a.y[i] = y;
  a.invulnerable[i] = Math.max(a.invulnerable[i], secondsToTicks(s.invulnerableS));
}

function wave(world: World, i: number, s: WaveSpell, aim: number): void {
  const p = launch(
    world,
    i,
    s.id,
    s.element,
    aim,
    s.speed,
    s.thickness,
    s.range,
    s.damage,
    s.knockback,
  );
  p.halfWidth = s.halfWidth;
  p.flags = ProjectileFlag.Wave | ProjectileFlag.Pierce;
  world.projectiles.spawn(p);
}

function tempest(world: World, slot: number, s: TempestSpell): void {
  world.tempest[slot] = secondsToTicks(s.durationS);
  world.tempestRehit.fill(0, slot * ACTOR_CAPACITY, slot * ACTOR_CAPACITY + ACTOR_CAPACITY);
}

/** Resolves a spell whose cast just completed. */
export function castSpell(
  world: World,
  slot: number,
  i: number,
  s: SpellDef,
  aim: number,
  input: InputFrame | undefined,
): void {
  const a = world.actors;
  const e = world.events.push(SimEventType.SpellEffect, world.tick, i);
  e.x = a.x[i];
  e.y = a.y[i];
  e.angle = aim;
  e.amount = s.id;
  e.element = s.element;
  switch (s.kind) {
    case 'projectile':
      projectileSpell(world, i, s, aim);
      break;
    case 'nova':
      nova(world, i, s);
      break;
    case 'chain':
      chain(world, i, s, aim);
      break;
    case 'blink':
      blink(world, i, s, aim, input);
      break;
    case 'wave':
      wave(world, i, s, aim);
      break;
    case 'tempest':
      tempest(world, slot, s);
      break;
  }
}

/** Blade Tempest: blades orbit the caster and cut whatever they pass (SPEC §5.3). */
export function stepTempest(world: World): void {
  const a = world.actors;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    if (world.tempest[slot] === 0) continue;
    const i = world.playerActor[slot];
    const s = world.playerLoadout[slot].ultimate;
    if (i < 0 || a.alive[i] !== 1 || s.kind !== 'tempest') {
      world.tempest[slot] = 0;
      continue;
    }
    world.tempest[slot]--;
    const base = slot * ACTOR_CAPACITY;
    for (let t = 0; t < ACTOR_CAPACITY; t++)
      if (world.tempestRehit[base + t] > 0) world.tempestRehit[base + t]--;
    const elapsed = secondsToTicks(s.durationS) - world.tempest[slot];
    const turn = Math.round((elapsed * s.spin * 65536) / TUNING.simHz);
    spec.damage = s.damage;
    spec.element = s.element;
    spec.knockback = TUNING.knockback.light;
    spec.poise = 3;
    spec.heavy = false;
    spec.stop = 0;
    spec.stacks = 0;
    spec.flags = 0;
    spec.kind = HitKind.Spell;
    spec.kind = HitKind.Spell;
    for (let b = 0; b < s.blades; b++) {
      const angle = (turn + Math.round((b * 65536) / s.blades)) & 0xffff;
      const bx = a.x[i] + cos16(angle) * s.orbitRadius;
      const by = a.y[i] + sin16(angle) * s.orbitRadius;
      const n = world.grid.query(bx, by, s.bladeRadius, 64, candidates);
      for (let k = 0; k < n; k++) {
        const t = candidates[k];
        if (
          t === i ||
          a.alive[t] !== 1 ||
          world.tempestRehit[base + t] > 0 ||
          !hostile(world, i, t)
        )
          continue;
        const dx = a.x[t] - bx;
        const dy = a.y[t] - by;
        const reach = s.bladeRadius + a.radius[t];
        if (dx * dx + dy * dy > reach * reach) continue;
        world.tempestRehit[base + t] = secondsToTicks(s.rehitS);
        dealHit(world, i, t, spec, atan2Angle(a.y[t] - a.y[i], a.x[t] - a.x[i]), 0);
      }
    }
  }
}
