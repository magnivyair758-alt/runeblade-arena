/**
 * Projectiles each tick: fly, burn the ground under fire, stop at walls, hit hostile actors
 * (circles; waves as a wide front) and explode where they end (SPEC §4.4, §5.2).
 */

import { ACTOR_CAPACITY } from '../../config/constants';
import { Element } from '../../content/elements';
import { TICK_S } from '../../content/tuning';
import { atan2Angle } from '../../core/dmath';
import { EventFlag, SimEventType } from '../events';
import { TEAM_NEUTRAL } from '../actors';
import { ProjectileFlag } from '../projectiles';
import type { World } from '../world';
import { Mod } from '../../content/boons';
import { SpellId } from '../../content/spells';
import {
  dealArea,
  dealHit,
  Guard,
  guardState,
  HIT_STOP,
  HitKind,
  makeSpec,
  mod,
  parry,
  slotOf,
  touchFire,
} from './damage';
import { launch } from './spells';

const spec = makeSpec();
const candidates = new Int32Array(ACTOR_CAPACITY);

function fillSpec(world: World, p: number): void {
  const ps = world.projectiles;
  spec.damage = ps.damage[p];
  spec.element = ps.element[p] as typeof spec.element;
  spec.knockback = ps.knockback[p];
  spec.poise = ps.flags[p] & ProjectileFlag.Wave ? 10 : 4;
  spec.heavy = false;
  spec.stop = HIT_STOP.light;
  spec.stacks = ps.stacks[p];
  spec.flags = 0;
  // Kind 0 is a weapon bolt (or an enemy shot); spell projectiles carry their spell id.
  spec.kind = ps.kind[p] === 0 ? HitKind.Weapon : HitKind.Spell;
}

/** Cinder Bloom boon: a Fireball bursts into smaller embers that fly on and explode. */
function split(world: World, p: number): void {
  const ps = world.projectiles;
  const owner = ps.owner[p];
  const count = mod(world, slotOf(world, owner), Mod.FireballSplit);
  if (count <= 0 || owner < 0 || world.actors.alive[owner] !== 1) return;
  const base = atan2Angle(ps.vy[p], ps.vx[p]);
  for (let k = 0; k < count; k++) {
    const angle = (base + Math.round(((k - (count - 1) / 2) * 65536) / 10)) & 0xffff;
    const q = launch(world, owner, SpellId.None, Element.Fire, angle, 520, 9, 200, 8, 120);
    q.x = ps.x[p];
    q.y = ps.y[p];
    q.explodeRadius = 38;
    world.projectiles.spawn(q);
  }
}

/** Ends projectile p at its position, exploding if it explodes. */
function end(world: World, p: number): void {
  const ps = world.projectiles;
  const exploded = ps.explodeRadius[p] > 0;
  if (exploded && ps.kind[p] === SpellId.Fireball) split(world, p);
  if (exploded) {
    fillSpec(world, p);
    const e = world.events.push(SimEventType.Explosion, world.tick, ps.owner[p]);
    e.x = ps.x[p];
    e.y = ps.y[p];
    e.amount = ps.explodeRadius[p];
    e.element = ps.element[p];
    dealArea(world, ps.owner[p], ps.x[p], ps.y[p], ps.explodeRadius[p], spec, 0, -1);
  }
  const e = world.events.push(SimEventType.ProjectileEnd, world.tick, ps.owner[p]);
  e.x = ps.x[p];
  e.y = ps.y[p];
  e.amount = ps.kind[p];
  e.element = ps.element[p];
  e.flags = exploded ? EventFlag.Heavy : 0;
  ps.despawn(p);
}

/** True when (x, y) is inside a solid block. Waves wash over blocks; everything else stops. */
function inBlock(world: World, x: number, y: number): boolean {
  for (const b of world.arena.blocks) {
    if (x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h) return true;
  }
  return false;
}

/** Distance squared from (px, py) to the wave front of projectile p. */
function waveDistance2(world: World, p: number, px: number, py: number): number {
  const ps = world.projectiles;
  const speed = Math.sqrt(ps.vx[p] * ps.vx[p] + ps.vy[p] * ps.vy[p]) || 1;
  // Unit vector along the front (perpendicular to travel).
  const ux = -ps.vy[p] / speed;
  const uy = ps.vx[p] / speed;
  const dx = px - ps.x[p];
  const dy = py - ps.y[p];
  const along = Math.max(-ps.halfWidth[p], Math.min(ps.halfWidth[p], dx * ux + dy * uy));
  const cx = dx - ux * along;
  const cy = dy - uy * along;
  return cx * cx + cy * cy;
}

export function stepProjectiles(world: World): void {
  const ps = world.projectiles;
  const a = world.actors;
  for (let p = 0; p < ps.highWater; p++) {
    if (ps.alive[p] !== 1) continue;
    ps.x[p] += ps.vx[p] * TICK_S;
    ps.y[p] += ps.vy[p] * TICK_S;
    ps.age[p]++;
    if (ps.element[p] === Element.Fire && ps.age[p] % 3 === 0) {
      touchFire(world, ps.x[p], ps.y[p], ps.radius[p], ps.owner[p]);
    }
    const r = ps.radius[p];
    if (
      ps.x[p] < r ||
      ps.y[p] < r ||
      ps.x[p] > world.arena.width - r ||
      ps.y[p] > world.arena.height - r ||
      ((ps.flags[p] & ProjectileFlag.Wave) === 0 && inBlock(world, ps.x[p], ps.y[p]))
    ) {
      end(world, p);
      continue;
    }
    const isWave = (ps.flags[p] & ProjectileFlag.Wave) !== 0;
    const reach = r + ps.halfWidth[p];
    const n = world.grid.query(ps.x[p], ps.y[p], reach, 64, candidates);
    let ended = false;
    for (let k = 0; k < n && !ended; k++) {
      const t = candidates[k];
      const owner = ps.owner[p];
      if (t === owner || a.alive[t] !== 1 || a.invulnerable[t] > 0) continue;
      if (a.team[t] === ps.team[p] && a.team[t] !== TEAM_NEUTRAL) continue;
      const touch = r + a.radius[t];
      const dx = a.x[t] - ps.x[p];
      const dy = a.y[t] - ps.y[p];
      const d2 = isWave ? waveDistance2(world, p, a.x[t], a.y[t]) : dx * dx + dy * dy;
      if (d2 > touch * touch || !ps.markHit(p, t)) continue;
      if (guardState(world, t, atan2Angle(ps.vy[p], ps.vx[p])) === Guard.Parry) {
        // Parried: the shot turns around and now belongs to the parrier.
        parry(world, t, -1);
        ps.vx[p] = -ps.vx[p];
        ps.vy[p] = -ps.vy[p];
        ps.team[p] = a.team[t];
        ps.owner[p] = t;
        ps.hitMask.fill(0, p * 4, p * 4 + 4);
        ps.markHit(p, t);
        ended = true;
        continue;
      }
      if (ps.explodeRadius[p] > 0) {
        end(world, p);
        ended = true;
        continue;
      }
      fillSpec(world, p);
      const dir = atan2Angle(ps.vy[p], ps.vx[p]);
      dealHit(world, owner, t, spec, dir, 0);
      if ((ps.flags[p] & ProjectileFlag.Pierce) === 0) {
        const e = world.events.push(SimEventType.ProjectileEnd, world.tick, owner);
        e.x = ps.x[p];
        e.y = ps.y[p];
        e.amount = ps.kind[p];
        e.element = ps.element[p];
        ps.despawn(p);
        ended = true;
      }
    }
    if (ended || ps.alive[p] !== 1) continue;
    if (ps.life[p] <= 1) end(world, p);
    else ps.life[p]--;
  }
}
