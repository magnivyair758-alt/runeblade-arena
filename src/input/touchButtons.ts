/**
 * Touch action buttons (SPEC §10.3): a large Attack button (88 px) and a Dash button on the right.
 * Each follows one pointer id. Dragging away from Attack aims by hand; a tap uses smart auto-aim.
 * Pure state: positions are CSS px; the HUD draws it and the InputManager reads it.
 */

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
/** Drag distance from the press point that switches Attack to manual aim, CSS px. */
const AIM_DRAG_PX = 18;

function spot(r: number): ButtonSpot {
  return { x: 0, y: 0, r, pressed: false, pointerId: -1 };
}

export class TouchButtons {
  readonly attack = spot(44);
  readonly dash = spot(34);
  /** Manual aim (radians) while Attack is dragged, else NaN. */
  dragAim = Number.NaN;
  /** Dash cooldown left as a fraction 0..1, set by the game for the radial wipe. */
  dashCooldown = 0;
  private startX = 0;
  private startY = 0;

  /** Places the buttons in the bottom-right corner, clear of the safe-area insets. */
  layout(screenW: number, screenH: number, safeRight: number, safeBottom: number): void {
    this.attack.x = screenW - safeRight - 24 - this.attack.r;
    this.attack.y = screenH - safeBottom - 22 - this.attack.r;
    this.dash.x = this.attack.x - this.attack.r - this.dash.r - 26;
    this.dash.y = this.attack.y + 12;
  }

  /** Offers a new touch; returns true when a button takes it. */
  down(pointerId: number, x: number, y: number): boolean {
    for (const b of [this.attack, this.dash]) {
      if (b.pressed) continue;
      const reach = b.r * HIT_SLOP;
      if ((x - b.x) ** 2 + (y - b.y) ** 2 > reach * reach) continue;
      b.pressed = true;
      b.pointerId = pointerId;
      if (b === this.attack) {
        this.startX = x;
        this.startY = y;
        this.dragAim = Number.NaN;
      }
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
    return this.dash.pressed && this.dash.pointerId === pointerId;
  }

  up(pointerId: number): boolean {
    for (const b of [this.attack, this.dash]) {
      if (!b.pressed || b.pointerId !== pointerId) continue;
      b.pressed = false;
      b.pointerId = -1;
      if (b === this.attack) this.dragAim = Number.NaN;
      return true;
    }
    return false;
  }

  cancel(): void {
    this.attack.pressed = false;
    this.dash.pressed = false;
    this.attack.pointerId = -1;
    this.dash.pointerId = -1;
    this.dragAim = Number.NaN;
  }

  /** InputFrame button bits for the buttons held now. */
  bits(): number {
    return (this.attack.pressed ? Button.Attack : 0) | (this.dash.pressed ? Button.Dash : 0);
  }
}
