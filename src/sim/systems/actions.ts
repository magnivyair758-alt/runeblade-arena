/**
 * Fighter action state machine (SPEC §4.4): idle, attack combo with startup, active and recovery
 * frames, dash with invulnerability and cooldown, stagger. Recovery frames cancel into a dash or
 * the next combo step; presses come from the input buffer.
 */

import { atan2Angle, cos16, sin16 } from '../../core/dmath';
import { AXIS_MAX, type InputFrame } from '../../core/inputFrame';
import { secondsToTicks, TUNING } from '../../content/tuning';
import { Action, NO_COMBO, type ActorStore } from '../actors';
import { SimEventType } from '../events';
import { Buffered, type World } from '../world';

export const DASH_TICKS = secondsToTicks(TUNING.dash.durationS);
export const DASH_SPEED = TUNING.dash.distance / (DASH_TICKS / TUNING.simHz);
const DASH_INVULNERABLE_TICKS = secondsToTicks(TUNING.dash.invulnerableS);
const DASH_COOLDOWN_TICKS = secondsToTicks(TUNING.dash.cooldownS);
export const STAGGER_TICKS = secondsToTicks(TUNING.poise.staggerS);
/** Ticks after a swing ends during which another press still continues the combo. */
const COMBO_GRACE_TICKS = 12;

function startDash(world: World, i: number, input: InputFrame | undefined): void {
  const a = world.actors;
  let dx = input ? input.moveX / AXIS_MAX : 0;
  let dy = input ? input.moveY / AXIS_MAX : 0;
  const len = Math.sqrt(dx * dx + dy * dy);
  if (len > 0) {
    dx /= len;
    dy /= len;
  } else {
    dx = cos16(a.aim[i]);
    dy = sin16(a.aim[i]);
  }
  a.setAction(i, Action.Dash);
  a.comboStep[i] = NO_COMBO;
  a.dashX[i] = dx;
  a.dashY[i] = dy;
  a.invulnerable[i] = DASH_INVULNERABLE_TICKS;
  a.dashCooldown[i] = DASH_COOLDOWN_TICKS;
  const e = world.events.push(SimEventType.DashStart, world.tick, i);
  e.x = a.x[i];
  e.y = a.y[i];
  e.angle = atan2Angle(dy, dx);
}

function startAttack(world: World, i: number, step: number, aim: number): void {
  const a = world.actors;
  a.setAction(i, Action.Attack);
  a.comboStep[i] = step;
  a.actionAim[i] = aim;
  a.aim[i] = aim;
  a.clearHitMask(i);
}

/** Starts the buffered action if the actor may act now; returns true when it did. */
function tryBuffered(
  world: World,
  slot: number,
  i: number,
  input: InputFrame | undefined,
  inRecovery: boolean,
): boolean {
  const a = world.actors;
  const want = world.buffered[slot];
  if (want === Buffered.Dash && a.dashCooldown[i] === 0) {
    world.buffered[slot] = Buffered.None;
    startDash(world, i, input);
    return true;
  }
  if (want !== Buffered.Attack) return false;
  const combo = world.playerWeapon[slot].combo;
  const last = combo.length - 1;
  let next = 0;
  if (inRecovery) {
    // Recovery of a non-final step chains into the next one; the finisher must finish first.
    if (a.comboStep[i] >= last) return false;
    next = a.comboStep[i] + 1;
  } else if (
    a.action[i] === Action.Idle &&
    a.comboStep[i] !== NO_COMBO &&
    a.actionTick[i] <= COMBO_GRACE_TICKS &&
    a.comboStep[i] < last
  ) {
    next = a.comboStep[i] + 1;
  }
  world.buffered[slot] = Buffered.None;
  startAttack(world, i, next, input ? input.aim & 0xffff : a.aim[i]);
  return true;
}

function endAction(a: ActorStore, i: number): void {
  a.setAction(i, Action.Idle);
}

/** Advances every player fighter's action by one tick. */
export function stepActions(world: World, inputs: readonly (InputFrame | undefined)[]): void {
  const a = world.actors;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const i = world.playerActor[slot];
    if (i < 0 || a.alive[i] !== 1 || a.freeze[i] > 0) continue;
    const input = inputs[slot];
    if (a.invulnerable[i] > 0) a.invulnerable[i]--;
    if (a.dashCooldown[i] > 0) a.dashCooldown[i]--;
    if (input && a.action[i] !== Action.Attack) a.aim[i] = input.aim & 0xffff;
    if (a.actionTick[i] < 0xffff) a.actionTick[i]++;
    const t = a.actionTick[i];

    switch (a.action[i]) {
      case Action.Stagger:
        if (t >= STAGGER_TICKS) endAction(a, i);
        break;
      case Action.Dash:
        if (t >= DASH_TICKS) {
          // Leave the dash at walking pace so control returns smoothly.
          a.vx[i] = a.dashX[i] * TUNING.fighter.moveSpeed * 0.6;
          a.vy[i] = a.dashY[i] * TUNING.fighter.moveSpeed * 0.6;
          endAction(a, i);
          tryBuffered(world, slot, i, input, false);
        }
        break;
      case Action.Attack: {
        const attack = world.playerWeapon[slot].combo[a.comboStep[i]];
        if (t === attack.startup) {
          const aim = a.actionAim[i];
          a.vx[i] = cos16(aim) * attack.lunge;
          a.vy[i] = sin16(aim) * attack.lunge;
          const e = world.events.push(SimEventType.Swing, world.tick, i);
          e.x = a.x[i];
          e.y = a.y[i];
          e.angle = aim;
          e.amount = a.comboStep[i];
        }
        const recoveryStart = attack.startup + attack.active;
        if (t >= recoveryStart && tryBuffered(world, slot, i, input, true)) break;
        if (t >= recoveryStart + attack.recovery) endAction(a, i);
        break;
      }
      default:
        tryBuffered(world, slot, i, input, false);
        break;
    }
  }
}

/** Is actor i's current attack in its active frames (hitbox live)? */
export function attackIsActive(world: World, slot: number, i: number): boolean {
  const a = world.actors;
  if (a.action[i] !== Action.Attack) return false;
  const attack = world.playerWeapon[slot].combo[a.comboStep[i]];
  const t = a.actionTick[i];
  return t >= attack.startup && t < attack.startup + attack.active;
}
