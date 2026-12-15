/**
 * Melee hit resolution: live arc hitboxes against hurtboxes, through the spatial hash. Damage,
 * reactions, knockback, stagger, hit-stop and events go through damage.ts (SPEC §4.4, §8.1).
 */

import { ACTOR_CAPACITY } from '../../config/constants';
import { degreesToAngle } from '../../core/dmath';
import { arcHitsCircle } from '../collision';
import type { World } from '../world';
import { attackIsActive } from './actions';
import { dealHit, HIT_STOP, HitKind, hostile, makeSpec } from './damage';
import { atan2Angle } from '../../core/dmath';

const candidates = new Int32Array(ACTOR_CAPACITY);
const spec = makeSpec();

/** Resolves every live melee hitbox this tick. */
export function stepHits(world: World): void {
  const a = world.actors;
  world.grid.rebuild(a);
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const i = world.playerActor[slot];
    if (i < 0 || a.alive[i] !== 1 || a.freeze[i] > 0 || !attackIsActive(world, slot, i)) continue;
    const attack = world.playerWeapon[slot].combo[a.comboStep[i]];
    if (attack.shape.kind !== 'arc') continue;
    const half = degreesToAngle(attack.shape.halfAngleDeg);
    spec.damage = attack.damage;
    spec.element = attack.element;
    spec.knockback = attack.knockback;
    spec.poise = attack.poiseDamage;
    spec.heavy = attack.heavy;
    spec.stop = attack.hitStop === 'heavy' ? HIT_STOP.heavy : HIT_STOP.light;
    spec.stacks = 0;
    spec.flags = attack.heavy ? 8 : 0;
    spec.kind = HitKind.Weapon;
    const n = world.grid.query(a.x[i], a.y[i], attack.shape.radius, 64, candidates);
    for (let k = 0; k < n; k++) {
      const t = candidates[k];
      if (t === i || a.alive[t] !== 1 || a.invulnerable[t] > 0 || !hostile(world, i, t)) continue;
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
      const dx = a.x[t] - a.x[i];
      const dy = a.y[t] - a.y[i];
      const dir = dx * dx + dy * dy > 0 ? atan2Angle(dy, dx) : a.actionAim[i];
      dealHit(world, i, t, spec, dir, 0);
    }
  }
}
