/**
 * Mouse input: pointer position for aiming, and buttons for attack (left) and weapon skill (right).
 */

import { MOUSE_BUTTONS } from './bindings';

export class MouseSource {
  /** Pointer position in CSS px relative to the viewport. */
  x = 0;
  y = 0;
  /** False until the mouse has moved over the game at least once. */
  hasPosition = false;
  lastActiveAt = Number.NEGATIVE_INFINITY;
  private pressed = 0;
  private travel = 0;
  private readonly element: HTMLElement;
  private readonly wakePx: number;
  private readonly now: () => number;

  constructor(element: HTMLElement, wakePx: number, now: () => number) {
    this.element = element;
    this.wakePx = wakePx;
    this.now = now;
  }

  attach(): void {
    this.element.addEventListener('pointermove', this.onMove);
    this.element.addEventListener('pointerdown', this.onButtons);
    this.element.addEventListener('pointerup', this.onButtons);
    window.addEventListener('blur', this.onBlur);
  }

  detach(): void {
    this.element.removeEventListener('pointermove', this.onMove);
    this.element.removeEventListener('pointerdown', this.onButtons);
    this.element.removeEventListener('pointerup', this.onButtons);
    window.removeEventListener('blur', this.onBlur);
  }

  /** InputFrame button bits for the mouse buttons held now. */
  buttonBits(): number {
    let bits = 0;
    for (const { mask, button } of MOUSE_BUTTONS) if (this.pressed & mask) bits |= button;
    return bits;
  }

  private readonly onMove = (e: PointerEvent): void => {
    if (e.pointerType !== 'mouse') return;
    if (this.hasPosition)
      this.travel += Math.abs(e.clientX - this.x) + Math.abs(e.clientY - this.y);
    this.x = e.clientX;
    this.y = e.clientY;
    this.hasPosition = true;
    this.pressed = e.buttons;
    if (this.travel >= this.wakePx) {
      this.travel = 0;
      this.lastActiveAt = this.now();
    }
  };

  private readonly onButtons = (e: PointerEvent): void => {
    if (e.pointerType !== 'mouse') return;
    this.pressed = e.buttons;
    this.x = e.clientX;
    this.y = e.clientY;
    this.hasPosition = true;
    if (e.type === 'pointerdown') {
      this.lastActiveAt = this.now();
      this.element.focus({ preventScroll: true });
    }
  };

  private readonly onBlur = (): void => {
    this.pressed = 0;
  };
}
