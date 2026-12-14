/**
 * Training dummy view: shadow, the baked dummy on its post, a wobble spring that tips it away from
 * each hit, the hit flash (pure white for 2 frames, then a warm tint for 3, SPEC §8.1), and status
 * looks (SPEC §4.5): burning glow, chilled blue, an ice shell when frozen, darker when wet or oiled.
 */

import { Container, Sprite, type Texture } from 'pixi.js';
import { DUMMY_SIZE } from './bake/dummy';
import type { Layers } from './renderApp';

const FLASH_WHITE_S = 2 / 60;
const FLASH_TINT_S = 5 / 60;

export class DummyView {
  private readonly shadow: Sprite;
  private readonly root = new Container();
  private readonly body: Sprite;
  private readonly flash: Sprite;
  private tilt = 0;
  private tiltVelocity = 0;
  private squash = 0;
  private flashAge = 1;
  private readonly aura: Sprite;
  private readonly shell: Sprite | null;
  private auraColor = 0;
  private auraTarget = 0;
  private aurAlpha = 0;

  constructor(texture: Texture, shadow: Texture, layers: Layers, shell?: Texture) {
    const anchor = {
      x: DUMMY_SIZE.footX / DUMMY_SIZE.width,
      y: DUMMY_SIZE.footY / DUMMY_SIZE.height,
    };
    this.shadow = new Sprite({ texture: shadow, anchor: 0.5, alpha: 0.8 });
    this.shadow.scale.set(0.9, 0.8);
    this.body = new Sprite({ texture, anchor });
    this.flash = new Sprite({ texture, anchor, alpha: 0 });
    this.flash.blendMode = 'add';
    this.aura = new Sprite({ texture, anchor, alpha: 0 });
    this.aura.blendMode = 'add';
    this.shell = shell ? new Sprite({ texture: shell, anchor, visible: false }) : null;
    this.root.addChild(this.body, this.aura, this.flash);
    if (this.shell) this.root.addChild(this.shell);
    layers.shadows.addChild(this.shadow);
    layers.actors.addChild(this.root);
  }

  /** Kicks the wobble away from the hit direction and starts the flash. */
  hit(angle: number, heavy: boolean): void {
    this.tiltVelocity += Math.cos(angle) * (heavy ? 9 : 4.5);
    this.squash = heavy ? 0.16 : 0.08;
    this.flashAge = 0;
  }

  /**
   * Status look for this frame: body tint, a glow over the body (0 alpha for none) and the ice
   * shell while frozen.
   */
  setStatus(tint: number, glowColor: number, glowAlpha: number, frozen: boolean): void {
    this.body.tint = tint;
    this.auraColor = glowColor;
    this.auraTarget = glowAlpha;
    if (this.shell) this.shell.visible = frozen;
    if (frozen) this.tiltVelocity *= 0.5;
  }

  update(x: number, y: number, dt: number): void {
    this.aurAlpha += (this.auraTarget - this.aurAlpha) * Math.min(1, dt * 10);
    this.aura.tint = this.auraColor;
    this.aura.alpha = this.aurAlpha;
    // Damped spring back to upright.
    const k = 140;
    const damping = 9;
    this.tiltVelocity += (-k * this.tilt - damping * this.tiltVelocity) * dt;
    this.tilt += this.tiltVelocity * dt;
    this.squash = Math.max(0, this.squash - dt * 1.2);
    this.root.position.set(x, y);
    this.root.zIndex = y;
    this.root.rotation = this.tilt * 0.12;
    this.root.scale.set(1 + this.squash, 1 - this.squash * 0.6);
    this.shadow.position.set(x, y + 2);

    this.flashAge += dt;
    if (this.flashAge < FLASH_WHITE_S) {
      this.flash.tint = 0xffffff;
      this.flash.alpha = 1;
    } else if (this.flashAge < FLASH_TINT_S) {
      this.flash.tint = 0xffe3a3;
      this.flash.alpha = 0.55;
    } else {
      this.flash.alpha = 0;
    }
  }

  destroy(): void {
    this.shadow.destroy();
    this.root.destroy({ children: true });
  }
}
