/**
 * Default control bindings (SPEC §10.1 and §10.2). Keys use KeyboardEvent.code, so bindings follow
 * physical key positions and work on any keyboard layout, Hebrew included.
 */

import { Button } from '../core/inputFrame';

export type KeyAction =
  | 'up'
  | 'down'
  | 'left'
  | 'right'
  | 'dash'
  | 'spell1'
  | 'spell2'
  | 'spell3'
  | 'ultimate'
  | 'interact'
  | 'emote'
  | 'scoreboard'
  | 'pause';

export type KeyboardBindings = Readonly<Record<KeyAction, readonly string[]>>;

/** Player 1 on a keyboard of their own: WASD plus mouse; arrow keys also move. */
export const KEYBOARD_SOLO: KeyboardBindings = {
  up: ['KeyW', 'ArrowUp'],
  down: ['KeyS', 'ArrowDown'],
  left: ['KeyA', 'ArrowLeft'],
  right: ['KeyD', 'ArrowRight'],
  dash: ['Space'],
  spell1: ['KeyQ'],
  spell2: ['KeyE'],
  spell3: ['KeyR'],
  ultimate: ['KeyF'],
  interact: ['KeyG'],
  emote: ['KeyT'],
  scoreboard: ['Tab'],
  pause: ['Escape'],
};

/** Button bit produced by each held key action. Movement and menu actions are handled separately. */
export const KEY_ACTION_BUTTONS: Readonly<Partial<Record<KeyAction, number>>> = {
  dash: Button.Dash,
  spell1: Button.Spell1,
  spell2: Button.Spell2,
  spell3: Button.Spell3,
  ultimate: Button.Ultimate,
  interact: Button.Interact,
  emote: Button.Emote,
};

/** Mouse buttons (PointerEvent.buttons bits) to InputFrame buttons. */
export const MOUSE_BUTTONS: readonly { readonly mask: number; readonly button: number }[] = [
  { mask: 1, button: Button.Attack }, // left
  { mask: 2, button: Button.Skill }, // right
];

/** Standard Gamepad button indices (https://w3c.github.io/gamepad/#remapping). */
export const PAD = {
  A: 0,
  B: 1,
  X: 2,
  Y: 3,
  LB: 4,
  RB: 5,
  LT: 6,
  RT: 7,
  Back: 8,
  Start: 9,
  L3: 10,
  R3: 11,
  Up: 12,
  Down: 13,
  Left: 14,
  Right: 15,
} as const;

/** Gamepad buttons to InputFrame buttons: RT attack, LT skill, A dash, X/Y/B spells, RB ultimate. */
export const GAMEPAD_BUTTONS: readonly { readonly index: number; readonly button: number }[] = [
  { index: PAD.RT, button: Button.Attack },
  { index: PAD.LT, button: Button.Skill },
  { index: PAD.A, button: Button.Dash },
  { index: PAD.X, button: Button.Spell1 },
  { index: PAD.Y, button: Button.Spell2 },
  { index: PAD.B, button: Button.Spell3 },
  { index: PAD.RB, button: Button.Ultimate },
  { index: PAD.Up, button: Button.Emote },
  { index: PAD.Down, button: Button.Emote },
  { index: PAD.Left, button: Button.Emote },
  { index: PAD.Right, button: Button.Emote },
];

/** Every key code used by a binding set; the game prevents the browser default for these. */
export function boundCodes(bindings: KeyboardBindings): ReadonlySet<string> {
  const codes = new Set<string>();
  for (const list of Object.values(bindings)) for (const code of list) codes.add(code);
  return codes;
}
