/**
 * Battleground bots (SPEC §6.5): they read the world and fill an InputFrame like a player would.
 * Perception is delayed by a reaction time that never goes below 180, 150, 120 or 90 ms per
 * difficulty; aim carries an error that shrinks with difficulty. They chain combos, guard or
 * parry with the Runeblade, dodge telegraphs and shots, kite with the staff, retreat when low,
 * and use spells and the ultimate.
 */

import { SPELLS, type SpellDef } from '../content/spells';
import { TUNING } from '../content/tuning';
import { Button, type InputFrame } from '../core/inputFrame';
import { Rng } from '../core/rng';
import { Action, ActorKind } from '../sim/actors';
import { COOLDOWN_SLOTS, type World } from '../sim/world';
import { ZoneKind } from '../sim/zones';

export type Difficulty = 'easy' | 'normal' | 'hard' | 'nightmare';

const PROFILE: Readonly<
  Record<Difficulty, { reactMs: number; aimErrorDeg: number; aggression: number; parry: number }>
> = {
  easy: { reactMs: 180, aimErrorDeg: 16, aggression: 0.45, parry: 0 },
  normal: { reactMs: 150, aimErrorDeg: 9, aggression: 0.65, parry: 0.15 },
  hard: { reactMs: 120, aimErrorDeg: 5, aggression: 0.8, parry: 0.4 },
  nightmare: { reactMs: 90, aimErrorDeg: 2, aggression: 0.95, parry: 0.7 },
};

const TAU = Math.PI * 2;
const toUnits = (radians: number): number => Math.round((radians / TAU) * 65536) & 0xffff;

export class FighterBot {
  private readonly rng: Rng;
  private readonly react: number;
  private readonly profile: (typeof PROFILE)[Difficulty];
  /** What the bot last "saw", refreshed every reaction period. */
  private target = -1;
  private seenX = 0;
  private seenY = 0;
  private seenVX = 0;
  private seenVY = 0;
  private threat = 0;
  private nextLook = 0;
  private strafe = 1;
  private aimError = 0;
  private guarding = 0;

  constructor(
    readonly slot: number,
    readonly difficulty: Difficulty,
    seed: number,
  ) {
    this.rng = new Rng(seed);
    this.profile = PROFILE[difficulty];
    this.react = Math.max(1, Math.round((this.profile.reactMs / 1000) * TUNING.simHz));
  }

  private look(world: World, me: number): void {
    const a = world.actors;
    let best = -1;
    let bestD = Infinity;
    for (let slot = 0; slot < world.playerActor.length; slot++) {
      const f = world.playerActor[slot];
      if (slot === this.slot || f < 0 || a.alive[f] !== 1 || a.hp[f] <= 0) continue;
      const d = Math.hypot(a.x[f] - a.x[me], a.y[f] - a.y[me]);
      // Prefer the wounded a little: bots smell blood.
      const score = d * (0.6 + 0.4 * (a.hp[f] / a.maxHp[f]));
      if (score < bestD) {
        bestD = score;
        best = f;
      }
    }
    this.target = best;
    if (best >= 0) {
      this.seenX = a.x[best];
      this.seenY = a.y[best];
      this.seenVX = a.vx[best] + a.kvx[best];
      this.seenVY = a.vy[best] + a.kvy[best];
    }
    // A threat: someone close winding up a blow at us, or something hostile flying at us.
    this.threat = 0;
    for (let slot = 0; slot < world.playerActor.length; slot++) {
      const f = world.playerActor[slot];
      if (slot === this.slot || f < 0 || a.hp[f] <= 0) continue;
      const d = Math.hypot(a.x[f] - a.x[me], a.y[f] - a.y[me]);
      if (d < 170 && (a.action[f] === Action.Attack || a.action[f] === Action.Cast))
        this.threat = 1;
    }
    const ps = world.projectiles;
    for (let p = 0; p < ps.highWater; p++) {
      if (ps.alive[p] !== 1 || ps.team[p] === a.team[me]) continue;
      const rx = a.x[me] - ps.x[p];
      const ry = a.y[me] - ps.y[p];
      const sp = Math.hypot(ps.vx[p], ps.vy[p]) || 1;
      const along = (rx * ps.vx[p] + ry * ps.vy[p]) / sp;
      const miss = Math.abs(rx * ps.vy[p] - ry * ps.vx[p]) / sp;
      if (along > 0 && along < 300 && miss < 50 + ps.halfWidth[p]) this.threat = 2;
    }
    const zs = world.zones;
    for (let z = 0; z < zs.highWater; z++) {
      if (zs.alive[z] !== 1) continue;
      const k = zs.kind[z];
      if (k !== ZoneKind.Mark && k !== ZoneKind.Lava && k !== ZoneKind.Ring) continue;
      if (Math.hypot(zs.x[z] - a.x[me], zs.y[z] - a.y[me]) < zs.radius[z] + 30) this.threat = 3;
    }
    this.aimError = ((this.rng.float() * 2 - 1) * this.profile.aimErrorDeg * Math.PI) / 180;
    if (this.rng.chance(0.08)) this.strafe = -this.strafe;
  }

  private spellReady(world: World, k: number): SpellDef | null {
    const spell = world.playerLoadout[this.slot].spells[k];
    return world.cooldowns[this.slot * COOLDOWN_SLOTS + k] === 0 ? spell : null;
  }

  /** Fills `out` with this tick's input. */
  think(world: World, out: InputFrame): void {
    out.buttons = 0;
    out.moveX = 0;
    out.moveY = 0;
    const a = world.actors;
    const me = world.playerActor[this.slot];
    if (me < 0 || a.alive[me] !== 1 || a.hp[me] <= 0 || a.kind[me] !== ActorKind.Fighter) return;
    if (world.tick >= this.nextLook) {
      this.nextLook = world.tick + this.react;
      this.look(world, me);
    }
    const t = this.target;
    if (t < 0) return;
    const dx = this.seenX - a.x[me];
    const dy = this.seenY - a.y[me];
    const d = Math.hypot(dx, dy) || 1;
    const weapon = world.playerWeapon[this.slot];
    const staff = weapon.combo[0].shape.kind === 'bolt';
    // Lead the aim a little, then add the difficulty's error.
    const lead = staff ? d / 900 : 0.05;
    const ax = this.seenX + this.seenVX * lead - a.x[me];
    const ay = this.seenY + this.seenVY * lead - a.y[me];
    out.aim = toUnits(Math.atan2(ay, ax) + this.aimError);

    const low = a.hp[me] < a.maxHp[me] * 0.3;
    let mx = 0;
    let my = 0;
    // Defence first.
    if (this.threat === 1 && weapon.guard && this.rng.chance(this.profile.parry + 0.25))
      this.guarding = 10;
    if (this.guarding > 0) {
      this.guarding--;
      out.buttons |= Button.Skill;
    } else if (this.threat >= 2 || (this.threat === 1 && this.rng.chance(0.3))) {
      mx = (-dy / d) * this.strafe;
      my = (dx / d) * this.strafe;
      if (a.dashCooldown[me] === 0) out.buttons |= Button.Dash;
    } else {
      const want = staff ? 360 : 80;
      const close = d > want + 30;
      const far = d < want - 40;
      if (low && d < 300) {
        mx = -dx / d;
        my = -dy / d;
      } else if (close && this.rng.chance(this.profile.aggression + 0.2)) {
        mx = dx / d;
        my = dy / d;
      } else if (far && staff) {
        mx = -dx / d;
        my = -dy / d;
      }
      // Circle while trading blows.
      mx += (-dy / d) * this.strafe * 0.45;
      my += (dx / d) * this.strafe * 0.45;
      const inReach = staff ? d < 650 : d < 125;
      if (inReach && (staff || world.tick % 2 === 0)) out.buttons |= Button.Attack;
      this.cast(world, me, d, out);
    }
    const len = Math.hypot(mx, my);
    if (len > 0) {
      out.moveX = Math.round((mx / Math.max(1, len)) * 127);
      out.moveY = Math.round((my / Math.max(1, len)) * 127);
    }
  }

  private cast(world: World, me: number, d: number, out: InputFrame): void {
    if (world.tick % 5 !== this.slot % 5 || !this.rng.chance(this.profile.aggression)) return;
    if (world.ultimate[this.slot] >= TUNING.ultimate.max && d < 220) {
      out.buttons |= Button.Ultimate;
      return;
    }
    const bits = [Button.Spell1, Button.Spell2, Button.Spell3];
    for (let k = 0; k < 3; k++) {
      const spell = this.spellReady(world, k);
      if (!spell || !this.fits(spell, d, world.actors.hp[me] / world.actors.maxHp[me])) continue;
      out.buttons |= bits[k];
      return;
    }
  }

  private fits(spell: SpellDef, d: number, health: number): boolean {
    switch (spell.kind) {
      case 'projectile':
        return d < spell.range * 0.75;
      case 'chain':
        return d < spell.range * 0.9;
      case 'nova':
        return d < spell.radius * 0.9;
      case 'wave':
        return d < spell.range * 0.8;
      case 'blink':
        return d > 420 || (health < 0.35 && d < 160);
      default:
        return SPELLS[spell.id] === spell;
    }
  }
}
