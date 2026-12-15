/**
 * Touch action buttons (SPEC §10.3): a large Attack button, Dash beside it, three spell buttons in
 * an arc around Attack and the Ultimate above the arc. Attack: tap for smart auto-aim, drag to aim.
 * Spells: drag to aim (a ground indicator shows where), release to cast; tap to quick-cast with
 * auto-aim; release over the cancel zone to cancel. Pure state machine: positions are CSS px.
 */

import { SPELL_SLOTS } from '../config/controls';
import { Button } from '../core/inputFrame';

export interface ButtonSpot {
  x: number;
  y: number;
  /** Drawn radius; touches register a little outside it. */
  r: number;
  pressed: boolean;
  pointerId: number;
}

const HIT_SLOP = 1.3;
/** Drag distance from the press point that switches to manual aim, CSS px. */
const AIM_DRAG_PX = 18;
const SPELL_BITS = [Button.Spell1, Button.Spell2, Button.Spell3] as const;

function spot(r: number): ButtonSpot {
  return { x: 0, y: 0, r, pressed: false, pointerId: -1 };
}

function inside(b: ButtonSpot, x: number, y: number, slop: number): boolean {
  const reach = b.r * slop;
  return (x - b.x) ** 2 + (y - b.y) ** 2 <= reach * reach;
}

export class TouchButtons {
  readonly attack = spot(44);
  readonly dash = spot(34);
  /** Hold to guard (weapons with a guard skill); hidden otherwise. */
  readonly guard = spot(32);
  /** Set by the game: whether the current weapon can guard. */
  guardShown = false;
  readonly spells: readonly ButtonSpot[] = [spot(30), spot(30), spot(30)];
  readonly ultimate = spot(32);
  /** Release a dragged spell here to cancel it. */
  readonly cancelZone = spot(30);
  /** Manual aim (radians) while Attack is dragged, else NaN. */
  dragAim = Number.NaN;
  /** Spell being dragged (0-2), or -1. */
  aimingSpell = -1;
  /** Manual aim of the dragged spell (radians), NaN while it is still a tap. */
  spellAim = Number.NaN;
  /** The dragged spell's finger is over the cancel zone. */
  cancelHover = false;
  /** Cooldown left per spell as a fraction 0..1, set by the game for the radial wipes. */
  readonly spellCooldown = [0, 0, 0];
  /** Ultimate meter 0..1 and whether it is in use, set by the game. */
  ultimateFill = 0;
  ultimateActive = false;
  /** Dash cooldown left as a fraction 0..1, set by the game for the radial wipe. */
  dashCooldown = 0;
  private startX = 0;
  private startY = 0;
  private spellStartX = 0;
  private spellStartY = 0;
  /** Spell casts released since the last sample, and their aim. */
  private pendingBits = 0;
  private pendingAim = Number.NaN;

  /** Places the buttons in the bottom-right corner, clear of the safe-area insets. */
  layout(screenW: number, screenH: number, safeRight: number, safeBottom: number): void {
    const a = this.attack;
    a.x = screenW - safeRight - 24 - a.r;
    a.y = screenH - safeBottom - 22 - a.r;
    this.dash.x = a.x - 175;
    this.dash.y = a.y + 8;
    this.guard.x = this.dash.x + 6;
    this.guard.y = this.dash.y - 92;
    // Spells in an arc around Attack, from left to above.
    // Two visible slots sit left and above; the hidden third keeps a spot off to the side.
    const angles = [212, 268, 160];
    for (let k = 0; k < 3; k++) {
      const rad = (angles[k] * Math.PI) / 180;
      this.spells[k].x = a.x + Math.cos(rad) * 100;
      this.spells[k].y = a.y + Math.sin(rad) * 100;
    }
    const ult = (250 * Math.PI) / 180;
    this.ultimate.x = a.x + Math.cos(ult) * 178;
    this.ultimate.y = a.y + Math.sin(ult) * 178;
    this.cancelZone.x = a.x - 20;
    this.cancelZone.y = Math.max(this.cancelZone.r + 16, a.y - 270);
  }

  /** Offers a new touch; returns true when a button takes it. */
  down(pointerId: number, x: number, y: number): boolean {
    if (!this.attack.pressed && inside(this.attack, x, y, HIT_SLOP)) {
      this.press(this.attack, pointerId);
      this.startX = x;
      this.startY = y;
      this.dragAim = Number.NaN;
      return true;
    }
    for (let k = 0; k < SPELL_SLOTS; k++) {
      const s = this.spells[k];
      if (s.pressed || this.aimingSpell >= 0 || !inside(s, x, y, HIT_SLOP)) continue;
      this.press(s, pointerId);
      this.aimingSpell = k;
      this.spellAim = Number.NaN;
      this.cancelHover = false;
      this.spellStartX = x;
      this.spellStartY = y;
      return true;
    }
    if (this.guardShown && !this.guard.pressed && inside(this.guard, x, y, HIT_SLOP)) {
      this.press(this.guard, pointerId);
      return true;
    }
    for (const b of [this.dash, this.ultimate]) {
      if (b.pressed || !inside(b, x, y, HIT_SLOP)) continue;
      this.press(b, pointerId);
      return true;
    }
    return false;
  }

  move(pointerId: number, x: number, y: number): boolean {
    if (this.attack.pressed && this.attack.pointerId === pointerId) {
      const dx = x - this.startX;
      const dy = y - this.startY;
      if (dx * dx + dy * dy >= AIM_DRAG_PX * AIM_DRAG_PX) this.dragAim = Math.atan2(dy, dx);
      return true;
    }
    if (this.aimingSpell >= 0 && this.spells[this.aimingSpell].pointerId === pointerId) {
      const dx = x - this.spellStartX;
      const dy = y - this.spellStartY;
      if (dx * dx + dy * dy >= AIM_DRAG_PX * AIM_DRAG_PX) this.spellAim = Math.atan2(dy, dx);
      this.cancelHover = inside(this.cancelZone, x, y, 1.4);
      return true;
    }
    return (
      (this.dash.pressed && this.dash.pointerId === pointerId) ||
      (this.guard.pressed && this.guard.pointerId === pointerId) ||
      (this.ultimate.pressed && this.ultimate.pointerId === pointerId)
    );
  }

  up(pointerId: number): boolean {
    if (this.attack.pressed && this.attack.pointerId === pointerId) {
      this.release(this.attack);
      this.dragAim = Number.NaN;
      return true;
    }
    if (this.aimingSpell >= 0 && this.spells[this.aimingSpell].pointerId === pointerId) {
      if (!this.cancelHover) {
        this.pendingBits |= SPELL_BITS[this.aimingSpell];
        this.pendingAim = this.spellAim;
      }
      this.release(this.spells[this.aimingSpell]);
      this.aimingSpell = -1;
      this.spellAim = Number.NaN;
      this.cancelHover = false;
      return true;
    }
    for (const b of [this.dash, this.guard, this.ultimate]) {
      if (!b.pressed || b.pointerId !== pointerId) continue;
      this.release(b);
      return true;
    }
    return false;
  }

  cancel(): void {
    for (const b of [this.attack, this.dash, this.guard, this.ultimate, ...this.spells])
      this.release(b);
    this.dragAim = Number.NaN;
    this.aimingSpell = -1;
    this.spellAim = Number.NaN;
    this.cancelHover = false;
    this.pendingBits = 0;
  }

  /** InputFrame button bits for the buttons held now (spells: released since the last call). */
  bits(): number {
    return (
      (this.attack.pressed ? Button.Attack : 0) |
      (this.dash.pressed ? Button.Dash : 0) |
      (this.guard.pressed ? Button.Skill : 0) |
      (this.ultimate.pressed ? Button.Ultimate : 0) |
      this.pendingBits
    );
  }

  /** Aim of the spell released this sample (NaN for a tap: auto-aim), then clears the release. */
  takeSpellRelease(): number {
    const aim = this.pendingAim;
    this.pendingBits = 0;
    this.pendingAim = Number.NaN;
    return aim;
  }

  private press(b: ButtonSpot, pointerId: number): void {
    b.pressed = true;
    b.pointerId = pointerId;
  }

  private release(b: ButtonSpot): void {
    b.pressed = false;
    b.pointerId = -1;
  }
}
