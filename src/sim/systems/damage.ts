/**
 * The damage pipeline shared by blades, bolts, spells and reactions (SPEC §4.4-4.6): reaction
 * check, shield, damage, poise and stagger, knockback, status, ultimate meter, hit-stop, events,
 * then the reaction's aftermath (Ignition blast, Conduction chain, Shatter shards, Steam cloud).
 */

import { ACTOR_CAPACITY } from '../../config/constants';
import { Element, type ElementId } from '../../content/elements';
import { REACTION, Reaction } from '../../content/statuses';
import { msToTicks, TUNING } from '../../content/tuning';
import { atan2Angle, cos16, sin16 } from '../../core/dmath';
import { BULWARK, CINDERHULK, HURT_INVULNERABLE_S, Species } from '../../content/enemies';
import { Mod, MOD_COUNT } from '../../content/boons';
import { degreesToAngle } from '../../core/dmath';
import { secondsToTicks } from '../../content/tuning';
import { Action, ActorKind, NO_COMBO, TEAM_NEUTRAL } from '../actors';
import { AiState } from '../aiState';
import { EventFlag, SimEventType } from '../events';
import type { World } from '../world';
import { ZoneKind } from '../zones';
import { defeat, staggerEnemy } from './defeat';
import { applyElementStatus, consumeStatuses, findReaction, TICKS } from './reactions';

export interface HitSpec {
  damage: number;
  element: ElementId;
  knockback: number;
  poise: number;
  heavy: boolean;
  /** Hit-stop ticks for the attacker and target; 0 for none. */
  stop: number;
  /** Chilled stacks (frost). */
  stacks: number;
  /** Extra EventFlag bits. */
  flags: number;
  /** What dealt it, for boon modifiers. */
  kind: HitKind;
}

export const HitKind = {
  Weapon: 0,
  Spell: 1,
  Other: 2,
} as const;

export type HitKind = (typeof HitKind)[keyof typeof HitKind];

export function makeSpec(): HitSpec {
  return {
    damage: 0,
    element: Element.Physical,
    knockback: 0,
    poise: 0,
    heavy: false,
    stop: 0,
    stacks: 0,
    flags: 0,
    kind: HitKind.Other,
  };
}

export const HIT_STOP = {
  light: msToTicks(TUNING.hitStopMs.light),
  heavy: msToTicks(TUNING.hitStopMs.heavy),
  kill: msToTicks(TUNING.hitStopMs.kill),
  reaction: msToTicks(TUNING.hitStopMs.reaction),
} as const;

/** Reactions chain into reactions at most this deep. */
const MAX_DEPTH = 3;
/** One scratch spec per depth, so chained reactions allocate nothing. */
const specs = [makeSpec(), makeSpec(), makeSpec(), makeSpec(), makeSpec()];
/**
 * Spatial-query results per depth: dealArea at depth d uses buffer d and a reaction's aftermath
 * at depth d uses buffer d + 1, so nested reactions never overwrite a list still being walked.
 */
const buffers = [0, 1, 2, 3, 4, 5].map(() => new Int32Array(ACTOR_CAPACITY));
/** Conduction marks targets already reached by the current chain. */
const chainMark = new Uint32Array(ACTOR_CAPACITY);
let chainStamp = 0;

const HURT_TICKS = secondsToTicks(HURT_INVULNERABLE_S);
const GUARD_HALF = degreesToAngle(BULWARK.guardDeg);

const FLINCH_TICKS = secondsToTicks(TUNING.flinchS);
const PARRY_TICKS = secondsToTicks(TUNING.guard.parryS);
const PARRY_STAGGER = secondsToTicks(TUNING.guard.parryStaggerS);
const COVER = degreesToAngle(TUNING.guard.coverDeg);

export const Guard = { None: 0, Block: 1, Parry: 2 } as const;

/** Whether a hit travelling along `dir` meets actor i's guard, and whether it is a parry. */
export function guardState(world: World, i: number, dir: number): number {
  const a = world.actors;
  if (a.kind[i] !== ActorKind.Fighter || a.action[i] !== Action.Guard) return Guard.None;
  const off = Math.abs(((((dir + 32768 - a.aim[i]) & 0xffff) + 32768) & 0xffff) - 32768);
  if (off > COVER) return Guard.None;
  return a.actionTick[i] <= PARRY_TICKS ? Guard.Parry : Guard.Block;
}

/** A parry: the blow is gone and the attacker reels (SPEC §5.1 Parry). */
export function parry(world: World, i: number, attacker: number): void {
  const a = world.actors;
  const e = world.events.push(SimEventType.Parried, world.tick, i);
  e.target = attacker;
  e.x = a.x[i];
  e.y = a.y[i];
  world.hitStop = Math.max(world.hitStop, HIT_STOP.heavy);
  if (attacker < 0 || a.alive[attacker] !== 1) return;
  if (a.kind[attacker] === ActorKind.Fighter) {
    a.setAction(attacker, Action.Stagger);
    a.comboStep[attacker] = NO_COMBO;
    a.stunned[attacker] = Math.max(a.stunned[attacker], PARRY_STAGGER);
  } else if (a.kind[attacker] === ActorKind.Enemy) {
    staggerEnemy(world, attacker);
  }
}

/** A boon modifier of a player slot (0 for none or for non-players). */
export function mod(world: World, slot: number, m: number): number {
  return slot < 0 ? 0 : world.mods[slot * MOD_COUNT + m];
}

/** Player slot of an actor that is a player fighter, else -1. */
export function slotOf(world: World, i: number): number {
  if (i < 0 || world.actors.kind[i] !== ActorKind.Fighter) return -1;
  const team = world.actors.team[i];
  return team < world.playerActor.length && world.playerActor[team] === i ? team : -1;
}

export function addMeter(world: World, slot: number, amount: number): void {
  if (slot < 0 || world.run.holding()) return;
  world.ultimate[slot] = Math.min(TUNING.ultimate.max, world.ultimate[slot] + amount);
}

/** True when a and b may hurt each other (dummies are everyone's target). */
export function hostile(world: World, source: number, target: number): boolean {
  if (source < 0) return true;
  const a = world.actors;
  return a.team[source] !== a.team[target] || a.team[target] === TEAM_NEUTRAL;
}

/** Queues a patch of fire for zones.ts: oil ignites, grass burns (Wildfire). */
export function touchFire(
  world: World,
  x: number,
  y: number,
  radius: number,
  source: number,
): void {
  const q = world.fireTouches;
  if (q.count >= q.x.length) return;
  q.x[q.count] = x;
  q.y[q.count] = y;
  q.r[q.count] = radius;
  q.source[q.count] = source;
  q.count++;
}

function emitReaction(
  world: World,
  source: number,
  target: number,
  id: number,
  x: number,
  y: number,
): void {
  const e = world.events.push(SimEventType.Reaction, world.tick, source);
  e.target = target;
  e.x = x;
  e.y = y;
  e.amount = id;
}

/**
 * One hit from `source` (actor index, or -1 for the world) on `target`, travelling in direction
 * `dir` (angle units).
 */
export function dealHit(
  world: World,
  source: number,
  target: number,
  spec: HitSpec,
  dir: number,
  depth = 0,
): void {
  const a = world.actors;
  if (a.alive[target] !== 1 || a.invulnerable[target] > 0 || a.hp[target] <= 0) return;
  const guard = guardState(world, target, dir);
  if (guard === Guard.Parry) {
    parry(world, target, source);
    return;
  }
  const rule = findReaction(a, target, spec.element, spec.heavy);
  const reaction = rule ? rule.id : 0;
  if (rule) consumeStatuses(a, target, rule.id);

  let damage = spec.damage * (rule ? rule.multiplier : 1);
  let flags = spec.flags | (spec.heavy ? EventFlag.Heavy : 0);
  let knockback = spec.knockback;
  if (guard === Guard.Block) {
    damage *= TUNING.guard.blockScale;
    knockback *= 0.3;
    flags |= EventFlag.Shielded;
    const b = world.events.push(SimEventType.Blocked, world.tick, target);
    b.target = source;
    b.x = a.x[target];
    b.y = a.y[target];
  }
  const by = slotOf(world, source);
  if (by >= 0) {
    if (spec.kind === HitKind.Weapon) damage *= 1 + mod(world, by, Mod.WeaponDamage);
    else if (spec.kind === HitKind.Spell) damage *= 1 + mod(world, by, Mod.SpellDamage);
    if (a.burning[target] > 0) damage *= 1 + mod(world, by, Mod.BurningBonus);
  }
  if (a.kind[target] === ActorKind.Enemy) {
    const species = a.species[target];
    if (species === Species.Bulwark && a.aiState[target] !== AiState.Stagger) {
      // The shield covers the front: hits travelling against its facing.
      const off = Math.abs(((((dir + 32768 - a.aim[target]) & 0xffff) + 32768) & 0xffff) - 32768);
      if (off <= GUARD_HALF) {
        damage *= spec.heavy ? BULWARK.guardHeavy : BULWARK.guardScale;
        knockback *= 0.3;
        flags |= EventFlag.Shielded;
      }
    } else if (species === Species.Cinderhulk && a.aiState[target] === AiState.Vent) {
      damage *= 1 + CINDERHULK.ventBonus;
    }
  }
  if (a.shield[target] > 0) {
    const absorbed = Math.min(a.shield[target], damage);
    a.shield[target] -= absorbed;
    damage -= absorbed;
    flags |= EventFlag.Shielded;
  }
  a.hp[target] -= damage;
  a.poise[target] -= spec.poise;
  a.sinceHit[target] = 0;
  const scale = a.kind[target] === ActorKind.Dummy ? TUNING.dummy.knockbackScale : 1;
  const nx = cos16(dir);
  const ny = sin16(dir);
  const mass =
    a.kind[target] === ActorKind.Enemy && a.species[target] === Species.Cinderhulk ? 0.08 : 1;
  if (knockback > 0 && a.kind[target] !== ActorKind.Barrel) {
    a.kvx[target] = nx * knockback * scale * mass;
    a.kvy[target] = ny * knockback * scale * mass;
  }
  if (a.poise[target] <= 0) {
    a.poise[target] = spec.heavy ? a.maxPoise[target] : 0;
    if (spec.heavy) {
      flags |= EventFlag.Stagger;
      if (a.kind[target] === ActorKind.Fighter) {
        a.setAction(target, Action.Stagger);
        a.comboStep[target] = NO_COMBO;
      } else if (a.kind[target] === ActorKind.Enemy) {
        staggerEnemy(world, target);
      }
      const s = world.events.push(SimEventType.Stagger, world.tick, source);
      s.target = target;
      s.x = a.x[target];
      s.y = a.y[target];
    }
  }
  const status = applyElementStatus(a, target, source, spec.element, spec.stacks, reaction);
  if (status > 0) {
    const s = world.events.push(SimEventType.Status, world.tick, source);
    s.target = target;
    s.amount = status;
    s.x = a.x[target];
    s.y = a.y[target];
  }
  addMeter(
    world,
    by,
    damage * TUNING.ultimate.perDamageDealt * (1 + mod(world, by, Mod.UltimateCharge)),
  );
  const hurt = slotOf(world, target);
  addMeter(world, hurt, damage * TUNING.ultimate.perDamageTaken);
  if (by >= 0) world.run.damage[by] += damage;
  // A struck fighter gets a moment untouchable, so a pack cannot lock it down.
  if (hurt >= 0 && by < 0) a.invulnerable[target] = Math.max(a.invulnerable[target], HURT_TICKS);

  // Light hits make a fighter reel for a moment, so combos connect (blocked hits do not).
  if (hurt >= 0 && !spec.heavy && guard === Guard.None && damage > 0) {
    a.stunned[target] = Math.max(a.stunned[target], FLINCH_TICKS);
  }
  const killed = a.hp[target] <= 0;
  if (killed) flags |= EventFlag.Kill;

  let stop = spec.stop;
  if (stop > 0 && reaction) stop = Math.max(stop, HIT_STOP.reaction);
  if (stop > 0 && flags & EventFlag.Kill) stop = Math.max(stop, HIT_STOP.kill);
  if (stop > 0 && slotOf(world, source) >= 0) {
    if (world.playerCount() > 1) {
      // Counted down at the start of each tick, so stop + 1 holds the pair for `stop` ticks.
      a.freeze[source] = Math.max(a.freeze[source], stop + 1);
      a.freeze[target] = Math.max(a.freeze[target], stop + 1);
    } else {
      world.hitStop = Math.max(world.hitStop, stop);
    }
  }

  const e = world.events.push(SimEventType.Hit, world.tick, source);
  e.target = target;
  e.x = a.x[target] - nx * a.radius[target] * 0.6;
  e.y = a.y[target] - ny * a.radius[target] * 0.6;
  e.angle = dir;
  e.amount = damage;
  e.flags = flags;
  e.element = spec.element;

  if (killed) defeat(world, source, target, depth);
  if (rule) {
    if (world.run.phase !== 0) world.run.reactions++;
    emitReaction(world, source, target, rule.id, a.x[target], a.y[target]);
    aftermath(world, source, target, rule.id, spec, depth);
  }
}

/** Everything a reaction does besides the triggering hit. */
function aftermath(
  world: World,
  source: number,
  target: number,
  reaction: number,
  spec: HitSpec,
  depth: number,
): void {
  if (depth >= MAX_DEPTH) return;
  const a = world.actors;
  const x = a.x[target];
  const y = a.y[target];
  const next = specs[depth + 1];
  switch (reaction) {
    case Reaction.Ignition:
      ignitionBlast(world, source, x, y, REACTION.ignition.radius, depth + 1);
      break;
    case Reaction.Conduction: {
      // Arcs to every Wet target within reach; each one conducts on in turn.
      if (depth === 0) chainMark[target] = ++chainStamp;
      next.damage = spec.damage;
      next.element = Element.Storm;
      next.knockback = 0;
      next.poise = spec.poise;
      next.heavy = false;
      next.stop = 0;
      next.stacks = 0;
      next.flags = EventFlag.Reaction;
      next.kind = HitKind.Other;
      const candidates = buffers[depth + 1];
      const n = world.grid.query(x, y, REACTION.conduction.chainRadius, 64, candidates);
      for (let k = 0; k < n; k++) {
        const t = candidates[k];
        if (
          t === target ||
          t === source ||
          chainMark[t] === chainStamp ||
          a.alive[t] !== 1 ||
          a.wet[t] === 0
        )
          continue;
        if (!hostile(world, source, t)) continue;
        const dx = a.x[t] - x;
        const dy = a.y[t] - y;
        if (dx * dx + dy * dy > REACTION.conduction.chainRadius ** 2) continue;
        chainMark[t] = chainStamp;
        const bolt = world.events.push(SimEventType.Bolt, world.tick, source);
        bolt.target = t;
        bolt.x = x;
        bolt.y = y;
        bolt.x2 = a.x[t];
        bolt.y2 = a.y[t];
        bolt.element = Element.Storm;
        dealHit(world, source, t, next, atan2Angle(dy, dx), depth + 1);
      }
      break;
    }
    case Reaction.Shatter: {
      next.damage = REACTION.shatter.shardDamage;
      next.element = Element.Physical;
      next.knockback = TUNING.knockback.light;
      next.poise = 4;
      next.heavy = false;
      next.stop = 0;
      next.stacks = 0;
      next.flags = EventFlag.Reaction;
      next.kind = HitKind.Other;
      dealArea(world, source, x, y, REACTION.shatter.shardRadius, next, depth + 1, target);
      break;
    }
    case Reaction.Steam:
      world.zones.spawn(ZoneKind.Steam, x, y, REACTION.steam.radius, TICKS.steam, source);
      break;
    default:
      break;
  }
}

/** Ignition blast (SPEC §4.6): fire damage, knockback and Burning in a radius. */
export function ignitionBlast(
  world: World,
  source: number,
  x: number,
  y: number,
  radius: number,
  depth: number,
): void {
  const spec = specs[Math.min(depth, specs.length - 1)];
  spec.damage = REACTION.ignition.damage;
  spec.element = Element.Fire;
  spec.knockback = REACTION.ignition.knockback;
  spec.poise = 20;
  spec.heavy = true;
  spec.stop = HIT_STOP.reaction;
  spec.stacks = 0;
  spec.flags = EventFlag.Reaction;
  spec.kind = HitKind.Other;
  const e = world.events.push(SimEventType.Explosion, world.tick, source);
  e.x = x;
  e.y = y;
  e.amount = radius;
  e.element = Element.Fire;
  e.flags = EventFlag.Heavy;
  dealArea(world, source, x, y, radius, spec, depth, -1);
}

/**
 * Hits every hostile actor within `radius` of (x, y), pushing outward. Fire also reaches the
 * ground (oil and grass). `exclude` skips one actor (the target that triggered a reaction).
 */
export function dealArea(
  world: World,
  source: number,
  x: number,
  y: number,
  radius: number,
  spec: HitSpec,
  depth: number,
  exclude: number,
  /** Team that is spared, when the source is gone (-1: the source's own team). */
  team = -1,
): void {
  const a = world.actors;
  if (spec.element === Element.Fire) touchFire(world, x, y, radius, source);
  const candidates = buffers[Math.min(depth, buffers.length - 1)];
  const n = world.grid.query(x, y, radius, 64, candidates);
  for (let k = 0; k < n; k++) {
    const t = candidates[k];
    if (t === source || t === exclude || a.alive[t] !== 1) continue;
    if (team >= 0 ? a.team[t] === team && a.team[t] !== TEAM_NEUTRAL : !hostile(world, source, t))
      continue;
    const dx = a.x[t] - x;
    const dy = a.y[t] - y;
    const reach = radius + a.radius[t];
    if (dx * dx + dy * dy > reach * reach) continue;
    const dir = dx * dx + dy * dy > 1e-6 ? atan2Angle(dy, dx) : a.aim[t];
    dealHit(world, source, t, spec, dir, depth);
  }
}
