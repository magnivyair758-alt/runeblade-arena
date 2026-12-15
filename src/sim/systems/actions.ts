/**
 * Fighter action state machine (SPEC §4.4): idle, attack combo with startup, active and recovery
 * frames, dash with invulnerability and cooldown, casting, stagger. Recovery frames cancel into a
 * dash, a spell or the next combo step; presses come from the input buffer. Frozen and shocked
 * fighters cannot act; chilled ones act 30% slower.
 */

import { atan2Angle, cos16, sin16 } from '../../core/dmath';
import { AXIS_MAX, Button, type InputFrame } from '../../core/inputFrame';
import { SPELLS, type SpellDef } from '../../content/spells';
import { STATUS } from '../../content/statuses';
import { secondsToTicks, TUNING } from '../../content/tuning';
import { Action, NO_COMBO, type ActorStore } from '../actors';
import { SimEventType } from '../events';
import { Buffered, COOLDOWN_SLOTS, SKILL_COOLDOWN, type World } from '../world';
import { Mod } from '../../content/boons';
import { ZoneKind } from '../zones';
import { mod, slotOf as slotOfFighter } from './damage';
import { castSpell, launch } from './spells';

const FROST_TRAIL_LIFE = secondsToTicks(1.6);

export const DASH_TICKS = secondsToTicks(TUNING.dash.durationS);
export const DASH_SPEED = TUNING.dash.distance / (DASH_TICKS / TUNING.simHz);
const DASH_INVULNERABLE_TICKS = secondsToTicks(TUNING.dash.invulnerableS);
const DASH_COOLDOWN_TICKS = secondsToTicks(TUNING.dash.cooldownS);
export const STAGGER_TICKS = secondsToTicks(TUNING.poise.staggerS);
/** Ticks after a swing ends during which another press still continues the combo. */
const COMBO_GRACE_TICKS = 12;
/** Chilled actors advance their action on this many ticks out of 10 (30% slower). */
const CHILL_STEPS = Math.round((1 - STATUS.chilled.slow) * 10);

/** Where an action may be cancelled from. */
const enum From {
  Free,
  AttackRecovery,
  CastRecovery,
}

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
  a.dashCooldown[i] = Math.round(
    DASH_COOLDOWN_TICKS / (1 + mod(world, slotOfFighter(world, i), Mod.DashCooldown)),
  );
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

function startCast(world: World, i: number, spell: SpellDef, aim: number): void {
  const a = world.actors;
  a.setAction(i, Action.Cast);
  a.castSpell[i] = spell.id;
  a.comboStep[i] = NO_COMBO;
  a.actionAim[i] = aim;
  a.aim[i] = aim;
  const e = world.events.push(SimEventType.Cast, world.tick, i);
  e.x = a.x[i];
  e.y = a.y[i];
  e.angle = aim;
  e.amount = spell.id;
  e.element = spell.element;
}

/** The spell a buffered press asks for, and its cooldown slot (-1 for the ultimate). */
function wantedSpell(world: World, slot: number, want: number): [SpellDef | null, number] {
  const loadout = world.playerLoadout[slot];
  if (want >= Buffered.Spell1 && want <= Buffered.Spell3) {
    return [loadout.spells[want - Buffered.Spell1], want - Buffered.Spell1];
  }
  if (want === Buffered.Skill) return [loadout.weapon.skill, SKILL_COOLDOWN];
  if (want === Buffered.Ultimate) return [loadout.ultimate, -1];
  return [null, 0];
}

/** Starts the buffered action if the actor may act now; returns true when it did. */
function tryBuffered(
  world: World,
  slot: number,
  i: number,
  input: InputFrame | undefined,
  from: From,
): boolean {
  const a = world.actors;
  const want = world.buffered[slot];
  if (want === Buffered.None) return false;
  const aim = input ? input.aim & 0xffff : a.aim[i];
  if (want === Buffered.Dash) {
    if (a.dashCooldown[i] > 0 || a.rooted[i] > 0) return false;
    world.buffered[slot] = Buffered.None;
    startDash(world, i, input);
    return true;
  }
  if (want !== Buffered.Attack) {
    const [spell, cd] = wantedSpell(world, slot, want);
    if (!spell) {
      world.buffered[slot] = Buffered.None;
      return false;
    }
    if (cd >= 0) {
      const k = slot * COOLDOWN_SLOTS + cd;
      if (world.cooldowns[k] > 0) return false;
      world.cooldowns[k] = Math.round(
        secondsToTicks(spell.cooldownS) * (1 - mod(world, slot, Mod.SpellCooldown)),
      );
    } else {
      if (world.ultimate[slot] < TUNING.ultimate.max || world.tempest[slot] > 0) return false;
      world.ultimate[slot] = 0;
    }
    world.buffered[slot] = Buffered.None;
    startCast(world, i, spell, aim);
    return true;
  }
  if (from === From.CastRecovery) return false;
  const combo = world.playerWeapon[slot].combo;
  const last = combo.length - 1;
  let next = 0;
  if (from === From.AttackRecovery) {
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
  startAttack(world, i, next, aim);
  return true;
}

function endAction(a: ActorStore, i: number): void {
  a.setAction(i, Action.Idle);
}

function attackFrame(
  world: World,
  slot: number,
  i: number,
  input: InputFrame | undefined,
  t: number,
): void {
  const a = world.actors;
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
    e.element = attack.element;
    const shape = attack.shape;
    if (shape.kind === 'bolt') {
      world.projectiles.spawn(
        launch(
          world,
          i,
          0,
          attack.element,
          aim,
          shape.speed,
          shape.radius,
          shape.range,
          attack.damage,
          attack.knockback,
        ),
      );
    }
  }
  const recoveryStart = attack.startup + attack.active;
  if (t >= recoveryStart && tryBuffered(world, slot, i, input, From.AttackRecovery)) return;
  if (t >= recoveryStart + attack.recovery) {
    endAction(a, i);
    tryBuffered(world, slot, i, input, From.Free);
  }
}

function castFrame(
  world: World,
  slot: number,
  i: number,
  input: InputFrame | undefined,
  t: number,
): void {
  const a = world.actors;
  const spell = SPELLS[a.castSpell[i]] as SpellDef | undefined;
  if (!spell) {
    endAction(a, i);
    return;
  }
  if (t === spell.castTicks) castSpell(world, slot, i, spell, a.actionAim[i], input);
  if (t > spell.castTicks && tryBuffered(world, slot, i, input, From.CastRecovery)) return;
  if (t >= spell.castTicks + spell.recoveryTicks) {
    // A press waiting for the cast to end starts now, before the buffer can expire.
    endAction(a, i);
    tryBuffered(world, slot, i, input, From.Free);
  }
}

/** Advances every player fighter's action by one tick. */
export function stepActions(world: World, inputs: readonly (InputFrame | undefined)[]): void {
  const a = world.actors;
  for (let slot = 0; slot < world.playerActor.length; slot++) {
    const base = slot * COOLDOWN_SLOTS;
    for (let k = 0; k < COOLDOWN_SLOTS; k++)
      if (world.cooldowns[base + k] > 0) world.cooldowns[base + k]--;
    const i = world.playerActor[slot];
    if (i < 0 || a.alive[i] !== 1 || a.freeze[i] > 0 || a.hp[i] <= 0) continue;
    const input = inputs[slot];
    if (a.invulnerable[i] > 0) a.invulnerable[i]--;
    if (a.dashCooldown[i] > 0) a.dashCooldown[i]--;
    if (a.disabled(i)) continue;
    if (input && a.action[i] !== Action.Attack && a.action[i] !== Action.Cast)
      a.aim[i] = input.aim & 0xffff;
    if (a.chilled[i] > 0 && world.tick % 10 >= CHILL_STEPS) continue;
    if (a.actionTick[i] < 0xffff) a.actionTick[i]++;
    const t = a.actionTick[i];

    switch (a.action[i]) {
      case Action.Stagger:
        if (t >= STAGGER_TICKS) endAction(a, i);
        break;
      case Action.Dash:
        if (mod(world, slot, Mod.DashFrostTrail) > 0 && t % 3 === 1) {
          world.zones.spawn(ZoneKind.Frost, a.x[i], a.y[i], 46, FROST_TRAIL_LIFE, i);
        }
        if (t >= DASH_TICKS) {
          // Leave the dash at walking pace so control returns smoothly.
          a.vx[i] = a.dashX[i] * TUNING.fighter.moveSpeed * 0.6;
          a.vy[i] = a.dashY[i] * TUNING.fighter.moveSpeed * 0.6;
          endAction(a, i);
          tryBuffered(world, slot, i, input, From.Free);
        }
        break;
      case Action.Attack:
        attackFrame(world, slot, i, input, t);
        break;
      case Action.Cast:
        castFrame(world, slot, i, input, t);
        break;
      case Action.Guard: {
        // Held guard: let go to drop it; a dash still gets out at once.
        const held = input !== undefined && (input.buttons & Button.Skill) !== 0;
        if (!held) endAction(a, i);
        else if (world.buffered[slot] === Buffered.Dash)
          tryBuffered(world, slot, i, input, From.Free);
        break;
      }
      default:
        if (world.playerWeapon[slot].guard && input && (input.buttons & Button.Skill) !== 0) {
          a.setAction(i, Action.Guard);
          a.comboStep[i] = NO_COMBO;
          if (world.buffered[slot] === Buffered.Skill) world.buffered[slot] = Buffered.None;
          break;
        }
        tryBuffered(world, slot, i, input, From.Free);
        break;
    }
  }
}

/** Is actor i's current attack an arc in its active frames (hitbox live)? */
export function attackIsActive(world: World, slot: number, i: number): boolean {
  const a = world.actors;
  if (a.action[i] !== Action.Attack) return false;
  const attack = world.playerWeapon[slot].combo[a.comboStep[i]];
  if (attack.shape.kind !== 'arc') return false;
  const t = a.actionTick[i];
  return t >= attack.startup && t < attack.startup + attack.active;
}
