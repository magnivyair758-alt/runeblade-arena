/**
 * Gamepad input through the Standard Gamepad mapping (SPEC §10.2).
 */

import type { InputTuning } from '../content/tuning';
import { GAMEPAD_BUTTONS } from './bindings';
import { applyRadialDeadZone, type DeviceSample } from './types';

/** The parts of a Gamepad this module reads; lets tests pass plain objects. */
export interface PadState {
  readonly axes: readonly number[];
  readonly buttons: readonly { readonly pressed: boolean; readonly value: number }[];
}

const stick: [number, number] = [0, 0];

function buttonDown(pad: PadState, index: number, triggerThreshold: number): boolean {
  const b = index < pad.buttons.length ? pad.buttons[index] : null;
  if (!b) return false;
  // Triggers report analog values; some pads flag `pressed` at a hair of travel.
  return b.value >= triggerThreshold || (b.pressed && b.value === 0);
}

/**
 * Pure: reads one standard-mapped gamepad into a DeviceSample.
 * Returns true when the pad shows deliberate input (stick past the dead zone or a button held).
 */
export function samplePad(pad: PadState, tuning: InputTuning, out: DeviceSample): boolean {
  applyRadialDeadZone(pad.axes[0] ?? 0, pad.axes[1] ?? 0, tuning.stickDeadZone, stick);
  out.moveX = stick[0];
  out.moveY = stick[1];
  let active = stick[0] !== 0 || stick[1] !== 0;

  const rx = pad.axes[2] ?? 0;
  const ry = pad.axes[3] ?? 0;
  const aimMagnitude = Math.hypot(rx, ry);
  out.hasAim = aimMagnitude >= tuning.aimStickThreshold;
  out.aimX = out.hasAim ? rx : 0;
  out.aimY = out.hasAim ? ry : 0;
  if (out.hasAim) active = true;

  let buttons = 0;
  for (const { index, button } of GAMEPAD_BUTTONS) {
    if (buttonDown(pad, index, tuning.triggerThreshold)) buttons |= button;
  }
  out.buttons = buttons;
  return active || buttons !== 0;
}

/** Polls navigator.getGamepads(); in solo play the most recently used pad drives player 1. */
export class GamepadSource {
  lastActiveAt = Number.NEGATIVE_INFINITY;
  /** Gamepad API blocked (e.g. by a host page's permissions policy). */
  blocked = false;
  /** Id string of the pad in use, for glyph selection. */
  activeId = '';
  private activeIndex = -1;
  private readonly tuning: InputTuning;
  private readonly now: () => number;
  private readonly scratch: DeviceSample = {
    moveX: 0,
    moveY: 0,
    aimX: 0,
    aimY: 0,
    hasAim: false,
    buttons: 0,
  };

  constructor(tuning: InputTuning, now: () => number) {
    this.tuning = tuning;
    this.now = now;
  }

  /** Reads every connected pad and fills `out` from the active one; returns false if none. */
  sample(out: DeviceSample): boolean {
    const pads = this.readPads();
    if (!pads) return false;
    for (const pad of pads) {
      if (!pad?.connected || pad.mapping !== 'standard') continue;
      if (samplePad(pad, this.tuning, this.scratch)) {
        if (pad.index !== this.activeIndex) {
          this.activeIndex = pad.index;
          this.activeId = pad.id;
        }
        this.lastActiveAt = this.now();
      }
    }
    const active = this.activeIndex >= 0 ? pads[this.activeIndex] : null;
    if (!active?.connected) {
      this.activeIndex = -1;
      return false;
    }
    samplePad(active, this.tuning, out);
    return true;
  }

  /** Dual-rumble on the active pad where supported (SPEC §9.4). */
  rumble(ms: number, strong: number, weak: number): void {
    const pads = this.readPads();
    const pad = pads && this.activeIndex >= 0 ? pads[this.activeIndex] : null;
    const actuator = pad
      ? (pad.vibrationActuator as GamepadHapticActuator | null | undefined)
      : null;
    if (!actuator) return;
    actuator
      .playEffect('dual-rumble', { duration: ms, strongMagnitude: strong, weakMagnitude: weak })
      .catch(() => undefined);
  }

  private readPads(): readonly (Gamepad | null)[] | null {
    if (this.blocked || typeof navigator.getGamepads !== 'function') return null;
    try {
      return navigator.getGamepads();
    } catch {
      this.blocked = true;
      return null;
    }
  }
}
