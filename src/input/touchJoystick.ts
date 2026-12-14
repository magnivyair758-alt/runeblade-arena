/**
 * Floating virtual joystick (SPEC §10.3): it appears where the thumb lands in the left zone, reads
 * the drag with a radial dead zone, and fades on release. Each joystick follows exactly one pointer
 * id, so a second finger never steals it. Pure state machine: positions are CSS px.
 */

import { applyRadialDeadZone } from './types';

export interface JoystickConfig {
  readonly radiusPx: number;
  readonly deadZone: number;
  /** Share of the viewport width, from the left edge, where a touch starts the joystick. */
  readonly zone: number;
}

export class TouchJoystick {
  /** Pointer id driving the joystick, or -1. */
  pointerId = -1;
  originX = 0;
  originY = 0;
  /** Knob position, clamped to the radius around the origin. */
  knobX = 0;
  knobY = 0;
  /** Output in [-1, 1] after the dead zone. */
  valueX = 0;
  valueY = 0;
  /** Time the joystick was released, for the fade-out. */
  releasedAt = Number.NEGATIVE_INFINITY;
  private readonly config: JoystickConfig;
  private readonly scratch: [number, number] = [0, 0];

  constructor(config: JoystickConfig) {
    this.config = config;
  }

  get active(): boolean {
    return this.pointerId !== -1;
  }

  get radius(): number {
    return this.config.radiusPx;
  }

  /** Offers a new touch; returns true when the joystick takes it. */
  down(pointerId: number, x: number, y: number, viewportWidth: number): boolean {
    if (this.active || x > viewportWidth * this.config.zone) return false;
    this.pointerId = pointerId;
    this.originX = x;
    this.originY = y;
    this.knobX = x;
    this.knobY = y;
    this.valueX = 0;
    this.valueY = 0;
    return true;
  }

  /** Updates the drag; ignores other pointers. Returns true if this pointer is the joystick's. */
  move(pointerId: number, x: number, y: number): boolean {
    if (pointerId !== this.pointerId) return false;
    const r = this.config.radiusPx;
    let dx = x - this.originX;
    let dy = y - this.originY;
    const distance = Math.hypot(dx, dy);
    if (distance > r) {
      dx = (dx / distance) * r;
      dy = (dy / distance) * r;
    }
    this.knobX = this.originX + dx;
    this.knobY = this.originY + dy;
    applyRadialDeadZone(dx / r, dy / r, this.config.deadZone, this.scratch);
    this.valueX = this.scratch[0];
    this.valueY = this.scratch[1];
    return true;
  }

  /** Ends the drag for this pointer. Returns true if it was the joystick's. */
  up(pointerId: number, now: number): boolean {
    if (pointerId !== this.pointerId) return false;
    this.pointerId = -1;
    this.valueX = 0;
    this.valueY = 0;
    this.releasedAt = now;
    return true;
  }

  /** Drops any drag, e.g. when the page loses focus. */
  cancel(now: number): void {
    if (this.active) this.up(this.pointerId, now);
  }
}
