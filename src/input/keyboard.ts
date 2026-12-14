/**
 * Keyboard input. Tracks held physical keys and turns them into a DeviceSample.
 */

import { boundCodes, KEY_ACTION_BUTTONS, type KeyAction, type KeyboardBindings } from './bindings';
import type { DeviceSample } from './types';

function held(down: ReadonlySet<string>, codes: readonly string[]): boolean {
  for (const code of codes) if (down.has(code)) return true;
  return false;
}

/** Pure: movement and buttons from the set of held key codes. */
export function sampleKeyboard(
  down: ReadonlySet<string>,
  bindings: KeyboardBindings,
  out: DeviceSample,
): DeviceSample {
  const x = (held(down, bindings.right) ? 1 : 0) - (held(down, bindings.left) ? 1 : 0);
  const y = (held(down, bindings.down) ? 1 : 0) - (held(down, bindings.up) ? 1 : 0);
  const length = Math.hypot(x, y);
  out.moveX = length > 0 ? x / length : 0;
  out.moveY = length > 0 ? y / length : 0;
  let buttons = 0;
  for (const action of Object.keys(KEY_ACTION_BUTTONS) as KeyAction[]) {
    const bit = KEY_ACTION_BUTTONS[action];
    if (bit !== undefined && held(down, bindings[action])) buttons |= bit;
  }
  out.buttons = buttons;
  out.hasAim = false;
  return out;
}

function isTextField(target: EventTarget | null): boolean {
  return (
    target instanceof HTMLInputElement ||
    target instanceof HTMLTextAreaElement ||
    (target instanceof HTMLElement && target.isContentEditable)
  );
}

/** Listens to the window's keyboard events while attached. */
export class KeyboardSource {
  /** Time of the last key press, in the clock passed to the constructor. */
  lastActiveAt = Number.NEGATIVE_INFINITY;
  readonly bindings: KeyboardBindings;
  private readonly down = new Set<string>();
  private readonly codes: ReadonlySet<string>;
  private readonly now: () => number;

  constructor(bindings: KeyboardBindings, now: () => number) {
    this.bindings = bindings;
    this.codes = boundCodes(bindings);
    this.now = now;
  }

  attach(): void {
    window.addEventListener('keydown', this.onKeyDown);
    window.addEventListener('keyup', this.onKeyUp);
    window.addEventListener('blur', this.onBlur);
  }

  detach(): void {
    window.removeEventListener('keydown', this.onKeyDown);
    window.removeEventListener('keyup', this.onKeyUp);
    window.removeEventListener('blur', this.onBlur);
    this.down.clear();
  }

  /** True while the key with this code is held. */
  isDown(code: string): boolean {
    return this.down.has(code);
  }

  sample(out: DeviceSample): DeviceSample {
    return sampleKeyboard(this.down, this.bindings, out);
  }

  private readonly onKeyDown = (e: KeyboardEvent): void => {
    if (isTextField(e.target) || e.ctrlKey || e.metaKey || e.altKey) return;
    if (!this.codes.has(e.code)) return;
    e.preventDefault();
    this.down.add(e.code);
    if (!e.repeat) this.lastActiveAt = this.now();
  };

  private readonly onKeyUp = (e: KeyboardEvent): void => {
    this.down.delete(e.code);
  };

  /** Keys released while the window had no focus never send keyup: forget them all. */
  private readonly onBlur = (): void => {
    this.down.clear();
  };
}
