/**
 * Touch input: routes touch and pen pointers to the floating joystick. Attack and spell buttons
 * join in Phase 1 and 2. Browser gesture defenses live in platform/touchDefense.ts.
 */

import type { InputTuning } from '../content/tuning';
import { TouchButtons } from './touchButtons';
import { TouchJoystick } from './touchJoystick';
import type { DeviceSample } from './types';

function isTouchLike(e: PointerEvent): boolean {
  return e.pointerType === 'touch' || e.pointerType === 'pen';
}

export class TouchSource {
  lastActiveAt = Number.NEGATIVE_INFINITY;
  readonly joystick: TouchJoystick;
  readonly buttons = new TouchButtons();
  private readonly element: HTMLElement;
  private readonly now: () => number;

  constructor(element: HTMLElement, tuning: InputTuning, now: () => number) {
    this.element = element;
    this.now = now;
    this.joystick = new TouchJoystick({
      radiusPx: tuning.touchJoystickRadiusPx,
      deadZone: tuning.touchDeadZone,
      zone: tuning.touchJoystickZone,
    });
  }

  attach(): void {
    const options = { passive: false } as const;
    this.element.addEventListener('pointerdown', this.onDown, options);
    this.element.addEventListener('pointermove', this.onMove, options);
    this.element.addEventListener('pointerup', this.onUp, options);
    this.element.addEventListener('pointercancel', this.onUp, options);
    window.addEventListener('blur', this.onBlur);
  }

  detach(): void {
    this.element.removeEventListener('pointerdown', this.onDown);
    this.element.removeEventListener('pointermove', this.onMove);
    this.element.removeEventListener('pointerup', this.onUp);
    this.element.removeEventListener('pointercancel', this.onUp);
    window.removeEventListener('blur', this.onBlur);
  }

  sample(out: DeviceSample): DeviceSample {
    out.moveX = this.joystick.valueX;
    out.moveY = this.joystick.valueY;
    out.buttons = this.buttons.bits();
    // A spell released this tick aims where it was dragged; otherwise the attack drag aims.
    const released = this.buttons.takeSpellRelease();
    const aim = Number.isNaN(released) ? this.buttons.dragAim : released;
    out.hasAim = !Number.isNaN(aim);
    out.aimX = out.hasAim ? Math.cos(aim) : 0;
    out.aimY = out.hasAim ? Math.sin(aim) : 0;
    return out;
  }

  private readonly onDown = (e: PointerEvent): void => {
    if (!isTouchLike(e)) return;
    // Taps on DOM controls (fullscreen, language) belong to them, not to the game.
    if (e.target instanceof HTMLElement && e.target.closest('[data-ui-control]')) return;
    e.preventDefault();
    this.lastActiveAt = this.now();
    const taken =
      this.buttons.down(e.pointerId, e.clientX, e.clientY) ||
      this.joystick.down(e.pointerId, e.clientX, e.clientY, window.innerWidth);
    if (taken) {
      try {
        this.element.setPointerCapture(e.pointerId);
      } catch {
        // Capture is optional: the element covers the screen anyway.
      }
    }
  };

  private readonly onMove = (e: PointerEvent): void => {
    if (!isTouchLike(e)) return;
    if (
      this.joystick.move(e.pointerId, e.clientX, e.clientY) ||
      this.buttons.move(e.pointerId, e.clientX, e.clientY)
    ) {
      e.preventDefault();
    }
  };

  private readonly onUp = (e: PointerEvent): void => {
    if (!isTouchLike(e)) return;
    if (!this.joystick.up(e.pointerId, this.now())) this.buttons.up(e.pointerId);
  };

  private readonly onBlur = (): void => {
    this.joystick.cancel(this.now());
    this.buttons.cancel();
  };
}
