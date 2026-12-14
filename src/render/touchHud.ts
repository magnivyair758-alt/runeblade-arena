/**
 * Touch HUD: draws the floating joystick (SPEC §10.3). While touch is the active device and the
 * joystick is idle, a faint ghost shows where to put the thumb.
 */

import { Sprite, type Container } from 'pixi.js';
import type { TouchJoystick } from '../input/touchJoystick';
import type { SpriteAtlas } from './bake/sprites';

/** The base texture's ring radius in its own CSS px. */
const BASE_RING_RADIUS = 64;

export class TouchHud {
  private readonly base: Sprite;
  private readonly knob: Sprite;

  constructor(atlas: SpriteAtlas, layer: Container) {
    this.base = new Sprite({ texture: atlas.stickBase, anchor: 0.5, visible: false });
    this.knob = new Sprite({ texture: atlas.stickKnob, anchor: 0.5, visible: false });
    layer.addChild(this.base, this.knob);
  }

  /**
   * @param showTouch touch is the active device
   * @param nowMs clock in the same units as joystick.releasedAt
   */
  update(
    stick: TouchJoystick,
    showTouch: boolean,
    nowMs: number,
    fadeS: number,
    screenW: number,
    screenH: number,
  ): void {
    const scale = stick.radius / BASE_RING_RADIUS;
    this.base.scale.set(scale);
    this.knob.scale.set(scale);

    if (stick.active) {
      this.show(stick.originX, stick.originY, stick.knobX, stick.knobY, 0.95);
      return;
    }
    const sinceRelease = (nowMs - stick.releasedAt) / 1000;
    if (sinceRelease < fadeS) {
      const k = 1 - sinceRelease / fadeS;
      this.show(stick.originX, stick.originY, stick.originX, stick.originY, 0.95 * k);
      return;
    }
    if (showTouch) {
      const gx = Math.max(stick.radius + 24, screenW * 0.16);
      const gy = Math.min(screenH - stick.radius - 24, screenH * 0.7);
      this.show(gx, gy, gx, gy, 0.3);
      return;
    }
    this.base.visible = false;
    this.knob.visible = false;
  }

  private show(bx: number, by: number, kx: number, ky: number, alpha: number): void {
    this.base.visible = true;
    this.knob.visible = true;
    this.base.position.set(bx, by);
    this.knob.position.set(kx, ky);
    this.base.alpha = alpha;
    this.knob.alpha = Math.min(1, alpha * 1.05);
  }
}
