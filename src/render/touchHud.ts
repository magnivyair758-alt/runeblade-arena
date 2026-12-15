/**
 * Touch HUD (SPEC §10.3): the floating joystick, and the Attack and Dash buttons with a press
 * scale (0.94) and the dash cooldown as a radial wipe. While touch is the active device and the
 * joystick is idle, a faint ghost shows where to put the thumb.
 */

import { Container, Graphics, Sprite } from 'pixi.js';
import type { TouchJoystick } from '../input/touchJoystick';
import type { FxAtlas } from './bake/fx';
import type { SpriteAtlas } from './bake/sprites';

/** The base texture's ring radius in its own CSS px. */
const BASE_RING_RADIUS = 64;

export interface TouchButtonView {
  readonly x: number;
  readonly y: number;
  readonly r: number;
  readonly pressed: boolean;
}

export interface TouchButtonsView {
  readonly attack: TouchButtonView;
  readonly dash: TouchButtonView;
  readonly guard: TouchButtonView;
  readonly guardShown: boolean;
  /** Dash cooldown left, 0..1. */
  readonly dashCooldown: number;
}

export class TouchHud {
  private readonly base: Sprite;
  private readonly knob: Sprite;
  private readonly buttons = new Container();
  private readonly attack: Sprite;
  private readonly dash: Sprite;
  private readonly guard: Sprite;
  private readonly wipe = new Graphics();
  private lastWipe = -1;

  constructor(atlas: SpriteAtlas, fx: FxAtlas, layer: Container) {
    this.base = new Sprite({ texture: atlas.stickBase, anchor: 0.5, visible: false });
    this.knob = new Sprite({ texture: atlas.stickKnob, anchor: 0.5, visible: false });
    this.attack = new Sprite({ texture: fx.buttonAttack, anchor: 0.5 });
    this.dash = new Sprite({ texture: fx.buttonDash, anchor: 0.5 });
    this.guard = new Sprite({ texture: fx.buttonGuard, anchor: 0.5 });
    this.buttons.addChild(this.attack, this.dash, this.guard, this.wipe);
    this.buttons.visible = false;
    layer.addChild(this.base, this.knob, this.buttons);
  }

  update(
    stick: TouchJoystick,
    buttons: TouchButtonsView,
    showTouch: boolean,
    nowMs: number,
    fadeS: number,
    screenW: number,
    screenH: number,
  ): void {
    this.updateStick(stick, showTouch, nowMs, fadeS, screenW, screenH);
    this.buttons.visible = showTouch;
    if (!showTouch) return;
    this.placeButton(this.attack, buttons.attack, 96);
    this.placeButton(this.dash, buttons.dash, 72);
    this.guard.visible = buttons.guardShown;
    if (buttons.guardShown) this.placeButton(this.guard, buttons.guard, 72);
    this.dash.alpha = buttons.dashCooldown > 0 ? 0.55 : 1;
    const wipe = Math.round(buttons.dashCooldown * 60) / 60;
    if (wipe !== this.lastWipe) {
      this.lastWipe = wipe;
      const g = this.wipe.clear();
      if (wipe > 0) {
        const { x, y, r } = buttons.dash;
        const start = -Math.PI / 2;
        g.moveTo(x, y)
          .arc(x, y, r, start, start + wipe * Math.PI * 2)
          .lineTo(x, y)
          .fill({ color: 0x07060d, alpha: 0.55 });
      }
    }
  }

  private placeButton(sprite: Sprite, b: TouchButtonView, texturePx: number): void {
    sprite.position.set(b.x, b.y);
    const scale = ((b.r + 3) * 2) / texturePx;
    sprite.scale.set(scale * (b.pressed ? 0.94 : 1));
    sprite.tint = b.pressed ? 0xfff2d0 : 0xffffff;
  }

  private updateStick(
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
