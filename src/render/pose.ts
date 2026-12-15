/**
 * Builds a fighter's pose for this frame from simulation state: position, aim, swing timing from
 * the attack's frame data, staff recoil after a bolt, glow while a spell charges.
 */

import { SPELLS, type SpellDef } from '../content/spells';
import { angleToRadians } from '../core/dmath';
import { Action } from '../sim/actors';
import type { World } from '../sim/world';
import type { FighterPose, SwingTiming } from './fighterView';

export function fillPose(
  world: World,
  slot: number,
  i: number,
  x: number,
  y: number,
  timeS: number,
  dtS: number,
  alpha: number,
  p: FighterPose,
  timing: SwingTiming,
): void {
  const a = world.actors;
  p.x = x;
  p.y = y;
  p.vx = a.vx[i];
  p.vy = a.vy[i];
  p.aim = angleToRadians(a.aim[i]);
  p.timeS = timeS;
  p.dtS = dtS;
  p.dashing = a.action[i] === Action.Dash;
  p.swing = null;
  p.recoil = 0;
  p.castGlow = 0;
  p.guarding = a.action[i] === Action.Guard;
  p.knock = Math.hypot(a.kvx[i], a.kvy[i]);
  p.staggered = a.action[i] === Action.Stagger || a.stunned[i] > 0;
  // Frozen during hit-stop, poses hold instead of sliding on.
  const held = world.hitStop > 0 || a.freeze[i] > 0;
  const tick = a.actionTick[i] + (held ? 0 : alpha);
  if (a.action[i] === Action.Attack) {
    const attack = world.playerWeapon[slot].combo[a.comboStep[i]];
    if (attack.shape.kind === 'bolt') {
      const since = tick - attack.startup;
      p.recoil = since >= 0 ? Math.max(0, 1 - since / 8) : 0;
      p.aim = angleToRadians(a.actionAim[i]);
      return;
    }
    timing.startup = attack.startup;
    timing.active = attack.active;
    timing.recovery = attack.recovery;
    timing.heavy = attack.heavy;
    p.swing = timing;
    p.swingAim = angleToRadians(a.actionAim[i]);
    p.swingTicks = tick;
    p.comboStep = a.comboStep[i];
  } else if (a.action[i] === Action.Cast) {
    const spell = SPELLS[a.castSpell[i]] as SpellDef | undefined;
    if (spell)
      p.castGlow =
        tick <= spell.castTicks
          ? tick / spell.castTicks
          : Math.max(0, 1 - (tick - spell.castTicks) / 8);
    p.aim = angleToRadians(a.actionAim[i]);
  }
}
