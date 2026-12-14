/**
 * Shared input types. Every device fills a DeviceSample; the InputManager merges them into one
 * InputFrame per player and tick.
 */

/** The device family a player used last; drives button prompts and the HUD layout. */
export type InputDevice = 'keyboardMouse' | 'gamepad' | 'touch';

/** One device's state for one tick, in device-neutral floats. */
export interface DeviceSample {
  /** Movement in [-1, 1] (+x right). */
  moveX: number;
  /** Movement in [-1, 1] (+y down). */
  moveY: number;
  /** Aim direction (any length); meaningful only when hasAim. */
  aimX: number;
  aimY: number;
  hasAim: boolean;
  /** Button bits (core/inputFrame Button). */
  buttons: number;
}

export function createDeviceSample(): DeviceSample {
  return { moveX: 0, moveY: 0, aimX: 0, aimY: 0, hasAim: false, buttons: 0 };
}

export function clearDeviceSample(sample: DeviceSample): void {
  sample.moveX = 0;
  sample.moveY = 0;
  sample.aimX = 0;
  sample.aimY = 0;
  sample.hasAim = false;
  sample.buttons = 0;
}

/**
 * Radial dead zone with rescaling: inside `deadZone` the stick reads zero, and the remaining travel
 * maps smoothly onto 0..1 so small motions still register just past the dead zone.
 * Writes the result into out[0], out[1].
 */
export function applyRadialDeadZone(
  x: number,
  y: number,
  deadZone: number,
  out: [number, number],
): [number, number] {
  const magnitude = Math.hypot(x, y);
  if (magnitude <= deadZone || magnitude === 0) {
    out[0] = 0;
    out[1] = 0;
    return out;
  }
  const scaled = Math.min(1, (magnitude - deadZone) / (1 - deadZone));
  out[0] = (x / magnitude) * scaled;
  out[1] = (y / magnitude) * scaled;
  return out;
}
