/**
 * Damage over time, enemy staggers and defeats: what happens when something runs out of health
 * (dummies reform, barrels explode, enemies fall and may heal their killer, fighters go down).
 */

import { atan2Angle } from '../../core/dmath';
import { Mod } from '../../content/boons';
import type { ElementId } from '../../content/elements';
import { BULWARK, CINDERHULK, Species } from '../../content/enemies';
import { secondsToTicks, TUNING } from '../../content/tuning';
import { Action, ActorKind } from '../actors';
import { AiState } from '../aiState';
import { SimEventType } from '../events';
import type { World } from '../world';
import { addMeter, ignitionBlast, mod, slotOf } from './damage';

const BULWARK_BROKEN = secondsToTicks(BULWARK.brokenS);
const ENEMY_STAGGER = secondsToTicks(TUNING.poise.staggerS);
const BOSS_STAGGER = secondsToTicks(CINDERHULK.staggerS);
/** Radius of an oil barrel's blast. */
const BARREL_BLAST = 120;
const MAX_DEPTH = 3;

/** Damage over time (burning, steam): no reactions, no knockback, no hit-stop. */
export function dealDot(
  world: World,
  source: number,
  target: number,
  amount: number,
  element: ElementId,
): void {
  const a = world.actors;
  if (a.alive[target] !== 1 || amount <= 0 || a.hp[target] <= 0) return;
  a.hp[target] -= amount;
  addMeter(world, slotOf(world, source), amount * TUNING.ultimate.perDamageDealt);
  const e = world.events.push(SimEventType.Dot, world.tick, source);
  e.target = target;
  e.x = a.x[target];
  e.y = a.y[target];
  e.amount = amount;
  e.element = element;
  if (a.hp[target] <= 0) defeat(world, source, target, 1);
}

/** Puts an enemy into its stagger: shields drop, attacks stop, tokens return. */
export function staggerEnemy(world: World, i: number): void {
  const a = world.actors;
  if (a.species[i] === Species.Cinderhulk && a.aiState[i] === AiState.Roar) return;
  a.aiState[i] = AiState.Stagger;
  a.aiTimer[i] = 0;
  const species = a.species[i];
  a.aiCooldown[i] =
    species === Species.Bulwark
      ? BULWARK_BROKEN
      : species === Species.Cinderhulk
        ? BOSS_STAGGER
        : ENEMY_STAGGER;
  a.hasToken[i] = 0;
}

/** What happens when something runs out of health. */
export function defeat(world: World, source: number, target: number, depth: number): void {
  const a = world.actors;
  const b = world.events.push(SimEventType.Break, world.tick, source);
  b.target = target;
  b.x = a.x[target];
  b.y = a.y[target];
  b.amount = a.kind[target] === ActorKind.Enemy ? a.species[target] : 0;
  b.element = a.kind[target];
  switch (a.kind[target]) {
    case ActorKind.Dummy:
      // Training dummies reform at once.
      a.hp[target] = a.maxHp[target];
      a.clearStatuses(target);
      break;
    case ActorKind.Barrel: {
      const x = a.x[target];
      const y = a.y[target];
      a.despawn(target);
      ignitionBlast(world, source, x, y, BARREL_BLAST, Math.min(depth + 1, MAX_DEPTH));
      break;
    }
    case ActorKind.Enemy: {
      a.hasToken[target] = 0;
      a.despawn(target);
      const by = slotOf(world, source);
      if (world.run.phase !== 0) world.run.kills++;
      if (by >= 0) {
        const fighter = world.playerActor[by];
        const heal = mod(world, by, Mod.KillHeal);
        if (heal > 0 && a.hp[fighter] > 0)
          a.hp[fighter] = Math.min(a.maxHp[fighter], a.hp[fighter] + heal);
      }
      break;
    }
    default: {
      // A fighter is down: it stands still until revived, or the round or run ends.
      const by = slotOf(world, source);
      if (by >= 0 && world.versus.phase !== 0) world.versus.kos[by]++;
      a.hp[target] = 0;
      a.setAction(target, Action.Idle);
      break;
    }
  }
}

const WALL_STUN = secondsToTicks(TUNING.wall.stunS);

/**
 * Knocked into a wall or a block fast enough: a wall-bang (bonus damage, a short stun, a bounce).
 * (nx, ny) is the wall's outward normal when known; zero means "reverse the knockback".
 * Returns true when it banged (the knockback was turned into a bounce).
 */
export function wallBang(
  world: World,
  i: number,
  x: number,
  y: number,
  nx: number,
  ny: number,
): boolean {
  const a = world.actors;
  const kind = a.kind[i];
  if ((kind !== ActorKind.Fighter && kind !== ActorKind.Enemy) || a.hp[i] <= 0) return false;
  if (kind === ActorKind.Enemy && a.species[i] === Species.Cinderhulk) return false;
  const speed = Math.sqrt(a.kvx[i] * a.kvx[i] + a.kvy[i] * a.kvy[i]);
  if (speed < TUNING.wall.minSpeed) return false;
  const bounce = -TUNING.wall.bounce;
  if (nx === 0 && ny === 0) {
    a.kvx[i] *= bounce;
    a.kvy[i] *= bounce;
  } else if (nx !== 0) {
    a.kvx[i] *= bounce;
  } else {
    a.kvy[i] *= bounce;
  }
  a.stunned[i] = Math.max(a.stunned[i], WALL_STUN);
  a.hp[i] -= TUNING.wall.damage;
  const e = world.events.push(SimEventType.WallHit, world.tick, -1);
  e.target = i;
  e.x = x;
  e.y = y;
  e.amount = speed;
  // Debris sprays off the wall, along its normal.
  if (nx !== 0 || ny !== 0) e.angle = atan2Angle(ny, nx);
  const h = world.events.push(SimEventType.Hit, world.tick, -1);
  h.target = i;
  h.x = x;
  h.y = y;
  h.amount = TUNING.wall.damage;
  h.flags = 1;
  if (a.hp[i] <= 0) defeat(world, -1, i, 1);
  return true;
}
