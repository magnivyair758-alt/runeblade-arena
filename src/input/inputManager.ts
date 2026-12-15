/**
 * Merges keyboard, mouse, gamepad and touch into one InputFrame per tick for the local player,
 * and tracks the last-used device so prompts and the HUD can switch instantly (SPEC §10.4).
 *
 * Local multiplayer (Phase 6) gives each player their own device set; this class then runs once per
 * player with only that player's devices.
 */

import type { InputTuning } from '../content/tuning';
import {
  clearInputFrame,
  quantizeAimRadians,
  quantizeAxis,
  type InputFrame,
} from '../core/inputFrame';
import { assistedAim, type AimTargets } from './aimAssist';
import { KEYBOARD_SOLO } from './bindings';
import { GamepadSource } from './gamepad';
import { KeyboardSource } from './keyboard';
import { MouseSource } from './mouse';
import { TouchSource } from './touch';
import { createDeviceSample, type DeviceSample, type InputDevice } from './types';

export interface ScreenPoint {
  x: number;
  y: number;
}

export interface InputManagerOptions {
  /** Element that receives pointer input (covers the game). */
  readonly element: HTMLElement;
  readonly tuning: InputTuning;
  /** Device assumed before the player touches anything. */
  readonly initialDevice: InputDevice;
  /** Screen position (CSS px) of the local fighter, for mouse aiming; null when unknown. */
  readonly getAimOrigin: () => ScreenPoint | null;
  /** Clock in milliseconds. */
  readonly now: () => number;
  /** Targets for smart aim and aim assist (world units), refreshed by the caller; null for none. */
  readonly getAimTargets?: () => AimTargets | null;
}

const DEG = Math.PI / 180;

/** Below this distance in CSS px the mouse is "on" the fighter and the aim keeps its last angle. */
const MOUSE_AIM_MIN_PX = 6;

export class InputManager {
  readonly keyboard: KeyboardSource;
  readonly mouse: MouseSource;
  readonly gamepad: GamepadSource;
  readonly touch: TouchSource;
  /** When set, sample() returns this instead of device input (dev tools and tests). */
  override: InputFrame | null = null;
  private device: InputDevice;
  private lastAim = 0;
  private readonly options: InputManagerOptions;
  /** Assist cones and range; set from content tuning by the caller. */
  aimAssist = { gamepadConeDeg: 12, touchSmartConeDeg: 70, rangeUnits: 460 };
  private readonly listeners = new Set<(device: InputDevice) => void>();
  private readonly kb: DeviceSample = createDeviceSample();
  private readonly pad: DeviceSample = createDeviceSample();
  private readonly finger: DeviceSample = createDeviceSample();

  constructor(options: InputManagerOptions) {
    this.options = options;
    this.device = options.initialDevice;
    this.keyboard = new KeyboardSource(KEYBOARD_SOLO, options.now);
    this.mouse = new MouseSource(options.element, options.tuning.mouseWakePx, options.now);
    this.gamepad = new GamepadSource(options.tuning, options.now);
    this.touch = new TouchSource(options.element, options.tuning, options.now);
  }

  /** The device family used last. */
  get activeDevice(): InputDevice {
    return this.device;
  }

  attach(): void {
    this.keyboard.attach();
    this.mouse.attach();
    this.touch.attach();
  }

  detach(): void {
    this.keyboard.detach();
    this.mouse.detach();
    this.touch.detach();
  }

  /** Subscribes to device switches; returns an unsubscribe function. */
  onDeviceChange(listener: (device: InputDevice) => void): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  /** Buttons to press for exactly one sampled frame (menus picking a boon, say). */
  private pulseBits = 0;

  /** Presses `bits` for the next sampled frame only. */
  pulse(bits: number): void {
    this.pulseBits |= bits;
  }

  /** Builds this tick's InputFrame. */
  sample(tick: number, out: InputFrame): InputFrame {
    if (this.override) {
      out.moveX = this.override.moveX;
      out.moveY = this.override.moveY;
      out.aim = this.override.aim;
      out.buttons = this.override.buttons;
      out.tick = tick;
      this.lastAim = out.aim;
      return out;
    }

    this.keyboard.sample(this.kb);
    const padConnected = this.gamepad.sample(this.pad);
    if (!padConnected) this.pad.moveX = this.pad.moveY = this.pad.buttons = 0;
    this.touch.sample(this.finger);
    this.updateActiveDevice();

    // Devices add up (keyboard plus a touchscreen laptop, say), then clamp to the unit circle.
    let mx = this.kb.moveX + this.pad.moveX + this.finger.moveX;
    let my = this.kb.moveY + this.pad.moveY + this.finger.moveY;
    const length = Math.hypot(mx, my);
    if (length > 1) {
      mx /= length;
      my /= length;
    }

    clearInputFrame(out);
    out.tick = tick;
    out.moveX = quantizeAxis(mx);
    out.moveY = quantizeAxis(my);
    out.buttons =
      this.kb.buttons |
      this.pad.buttons |
      this.finger.buttons |
      this.mouse.buttonBits() |
      this.pulseBits;
    this.pulseBits = 0;
    out.aim = this.resolveAim(mx, my, out.buttons);
    this.lastAim = out.aim;
    return out;
  }

  private resolveAim(mx: number, my: number, buttons: number): number {
    const moving = mx !== 0 || my !== 0;
    const t = this.options.getAimTargets?.() ?? null;
    switch (this.device) {
      case 'keyboardMouse': {
        const origin = this.options.getAimOrigin();
        if (this.mouse.hasPosition && origin) {
          const dx = this.mouse.x - origin.x;
          const dy = this.mouse.y - origin.y;
          if (Math.hypot(dx, dy) >= MOUSE_AIM_MIN_PX) return quantizeAimRadians(Math.atan2(dy, dx));
          return this.lastAim;
        }
        break;
      }
      case 'gamepad': {
        const raw = this.pad.hasAim
          ? Math.atan2(this.pad.aimY, this.pad.aimX)
          : moving
            ? Math.atan2(my, mx)
            : Number.NaN;
        if (Number.isNaN(raw)) break;
        // Aim assist: snap to a target inside a narrow cone around the stick direction.
        const snapped = t
          ? assistedAim(t, raw, this.assistCone(true), this.assistRange())
          : Number.NaN;
        return quantizeAimRadians(Number.isNaN(snapped) ? raw : snapped);
      }
      case 'touch': {
        if (this.finger.hasAim)
          return quantizeAimRadians(Math.atan2(this.finger.aimY, this.finger.aimX));
        // Smart auto-aim on attack: nearest target within the cone of the movement direction.
        if (buttons !== 0 && t) {
          const reference = moving ? Math.atan2(my, mx) : (this.lastAim / 65536) * Math.PI * 2;
          const smart = assistedAim(t, reference, this.assistCone(false), this.assistRange());
          if (!Number.isNaN(smart)) return quantizeAimRadians(smart);
        }
        break;
      }
    }
    return moving ? quantizeAimRadians(Math.atan2(my, mx)) : this.lastAim;
  }

  private assistCone(gamepad: boolean): number {
    return (gamepad ? this.aimAssist.gamepadConeDeg : this.aimAssist.touchSmartConeDeg) * DEG;
  }

  private assistRange(): number {
    return this.aimAssist.rangeUnits;
  }

  private updateActiveDevice(): void {
    const keyboardMouse = Math.max(this.keyboard.lastActiveAt, this.mouse.lastActiveAt);
    const gamepad = this.gamepad.lastActiveAt;
    const touch = this.touch.lastActiveAt;
    let next: InputDevice;
    const latest = Math.max(keyboardMouse, gamepad, touch);
    if (latest === Number.NEGATIVE_INFINITY) return;
    if (latest === touch) next = 'touch';
    else if (latest === gamepad) next = 'gamepad';
    else next = 'keyboardMouse';
    if (next !== this.device) {
      this.device = next;
      for (const listener of this.listeners) listener(next);
    }
  }
}
