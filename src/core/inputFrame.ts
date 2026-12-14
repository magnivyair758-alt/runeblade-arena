/**
 * InputFrame: what one player did in one simulation tick (SPEC §10).
 *
 * Keyboard, mouse, gamepad, touch, bots, replays and the network all produce this same structure,
 * so the simulation never knows where an input came from.
 */

export interface InputFrame {
  /** Simulation tick this input belongs to. */
  tick: number;
  /** Movement, int8 -127..127 (+x is right). */
  moveX: number;
  /** Movement, int8 -127..127 (+y is down). */
  moveY: number;
  /** Aim angle, uint16 0..65535 (see core/dmath). */
  aim: number;
  /** Bitmask of Button flags. */
  buttons: number;
}

/** Button bits of InputFrame.buttons. */
export const Button = {
  Attack: 1 << 0,
  Skill: 1 << 1,
  Dash: 1 << 2,
  Spell1: 1 << 3,
  Spell2: 1 << 4,
  Spell3: 1 << 5,
  Ultimate: 1 << 6,
  Interact: 1 << 7,
  Emote: 1 << 8,
} as const;

export type ButtonName = keyof typeof Button;

export const AXIS_MAX = 127;

/** Bytes of one InputFrame in network form, without its tick. */
export const INPUT_FRAME_BYTES = 6;

export function createInputFrame(): InputFrame {
  return { tick: 0, moveX: 0, moveY: 0, aim: 0, buttons: 0 };
}

export function clearInputFrame(frame: InputFrame): void {
  frame.moveX = 0;
  frame.moveY = 0;
  frame.buttons = 0;
}

export function copyInputFrame(target: InputFrame, source: InputFrame): InputFrame {
  target.tick = source.tick;
  target.moveX = source.moveX;
  target.moveY = source.moveY;
  target.aim = source.aim;
  target.buttons = source.buttons;
  return target;
}

/** Converts an analog axis in [-1, 1] to int8 -127..127. */
export function quantizeAxis(value: number): number {
  if (!Number.isFinite(value)) return 0;
  const v = Math.round(value * AXIS_MAX);
  return v > AXIS_MAX ? AXIS_MAX : v < -AXIS_MAX ? -AXIS_MAX : v;
}

/** Converts an angle in radians to uint16 angle units. */
export function quantizeAimRadians(radians: number): number {
  if (!Number.isFinite(radians)) return 0;
  return Math.round((radians / (2 * Math.PI)) * 65536) & 0xffff;
}

/** Writes the 6-byte network form of a frame; returns the bytes written. */
export function writeInputFrame(view: DataView, offset: number, frame: InputFrame): number {
  view.setInt8(offset, quantizeAxis(frame.moveX / AXIS_MAX));
  view.setInt8(offset + 1, quantizeAxis(frame.moveY / AXIS_MAX));
  view.setUint16(offset + 2, frame.aim & 0xffff, true);
  view.setUint16(offset + 4, frame.buttons & 0xffff, true);
  return INPUT_FRAME_BYTES;
}

/** Reads the 6-byte network form into `out`, stamping it with `tick`. */
export function readInputFrame(
  view: DataView,
  offset: number,
  tick: number,
  out: InputFrame,
): InputFrame {
  out.tick = tick;
  out.moveX = view.getInt8(offset);
  out.moveY = view.getInt8(offset + 1);
  out.aim = view.getUint16(offset + 2, true);
  out.buttons = view.getUint16(offset + 4, true);
  return out;
}
