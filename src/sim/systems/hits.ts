/**
 * Hit resolution: live attack hitboxes against hurtboxes, through the spatial hash. A hit deals
 * damage and poise damage, knocks the target back, may stagger it, starts hit-stop and emits a
 * Hit event for presentation (SPEC §4.4, §8.1).
 */

import { atan2Angle, cos16, degreesToAngle, sin16 } from '../../core/dmath';
import { msToTicks, TUNING } from '../../content/tuning';
import type { AttackDef } from '../../content/weapons';
import { Action, ActorKind, NO_COMBO, TEAM_NEUTRAL } from '../actors';
import { arcHitsCircle } from '../collision';
import { EventFlag, SimEventType } from '../events';
import type { World } from '../world';
import { attackIsActive } from './actions';

const candidates = new Int32Array(128);
const HIT_STOP = {
  light: msToTicks(TUNING.hitStopMs.light),
  heavy: msToTicks(TUNING.hitStopMs.heavy),
  kill: msToTicks(TUNING.hitStopMs.kill),
};

function applyHit(
  world: World,
  attacker: number,
  target: number,
  attack: AttackDef,
  localHitStop: boolean,
): void {
  const a = world.actors;
  const dx = a.x[target] - a.x[attacker];
  const dy = a.y[target] - a.y[attacker];
  const dist = Math.sqrt(dx * dx + dy * dy);
  const dir = dist > 0 ? atan2Angle(dy, dx) : a.actionAim[attacker];
  const nx = cos16(dir);
  const ny = sin16(dir);

  a.hp[target] -= attack.damage;
  a.poise[target] -= attack.poiseDamage;
  a.sinceHit[target] = 0;
  const scale = a.kind[target] === ActorKind.Dummy ? TUNING.dummy.knockbackScale : 1;
  a.kvx[target] = nx * attack.knockback * scale;
  a.kvy[target] = ny * attack.knockback * scale;

  let flags = attack.heavy ? EventFlag.Heavy | EventFlag.Finisher : 0;
  if (a.poise[target] <= 0) {
    a.poise[target] = attack.heavy ? a.maxPoise[target] : 0;
    if (attack.heavy) {
      flags |= EventFlag.Stagger;
      if (a.kind[target] === ActorKind.Fighter) {
        a.setAction(target, Action.Stagger);
        a.comboStep[target] = NO_COMBO;
      }
      const s = world.events.push(SimEventType.Stagger, world.tick, attacker);
      s.target = target;
      s.x = a.x[target];
      s.y = a.y[target];
    }
  }
  if (a.hp[target] <= 0) {
    flags |= EventFlag.Kill;
    const b = world.events.push(SimEventType.Break, world.tick, attacker);
    b.target = target;
    b.x = a.x[target];
    b.y = a.y[target];
    // Training dummies reform at once; fighter defeat arrives with versus play.
    a.hp[target] = a.team[target] === TEAM_NEUTRAL ? a.maxHp[target] : 0;
  }

  const stop =
    flags & EventFlag.Kill
      ? HIT_STOP.kill
      : attack.hitStop === 'heavy'
        ? HIT_STOP.heavy
        : HIT_STOP.light;
  if (localHitStop) {
    // Counted down at the start of each tick, so stop + 1 holds the pair for exactly `stop` ticks.
    a.freeze[attacker] = Math.max(a.freeze[attacker], stop + 1);
    a.freeze[target] = Math.max(a.freeze[target], stop + 1);
  } else {
    world.hitStop = Math.max(world.hitStop, stop);
  }

  const e = world.events.push(SimEventType.Hit, world.tick, attacker);
  e.target = target;
  e.x = a.x[target] - nx * a.radius[target] * 0.6;
  e.y = a.y[target] - ny * a.radius[target] * 0.6;
  e.angle = dir;
  e.amount = attack.damage;
  e.flags = flags;
}

/** Resolves every live hitbox this tick. */
export function stepHits(world: World): void {
  const a = world.actors;
  world.grid.rebuild(a);
  const localHitStop = world.playerCount() > 1;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const i = world.playerActor[slot];
    if (i < 0 || a.alive[i] !== 1 || a.freeze[i] > 0 || !attackIsActive(world, slot, i)) continue;
    const attack = world.playerWeapon[slot].combo[a.comboStep[i]];
    const half = degreesToAngle(attack.shape.halfAngleDeg);
    const n = world.grid.query(a.x[i], a.y[i], attack.shape.radius, 64, candidates);
    for (let k = 0; k < n; k++) {
      const t = candidates[k];
      if (t === i || a.alive[t] !== 1 || a.team[t] === a.team[i] || a.invulnerable[t] > 0) continue;
      if (
        !arcHitsCircle(
          a.x[i],
          a.y[i],
          a.actionAim[i],
          attack.shape.radius,
          half,
          a.x[t],
          a.y[t],
          a.radius[t],
        )
      ) {
        continue;
      }
      if (!a.markHit(i, t)) continue;
      applyHit(world, i, t, attack, localHitStop);
    }
  }
}
