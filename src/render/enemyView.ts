/**
 * One enemy on screen (SPEC §8.1): rises out of its spawn mark, bobs as it walks, squashes and
 * flashes white when hit, glows danger red while winding up, shows statuses like a dummy. The
 * Bulwark's shield turns with it; the Cinderhulk's furnace pulses and blazes while venting.
 */

import { Container, Sprite, type Texture } from 'pixi.js';
import { DANGER } from '../config/colors';
import { Species } from '../content/enemies';
import type { BodyArt, EnemyArt } from './bake/enemies';
import type { Layers } from './renderApp';

export interface EnemyPose {
  x: number;
  y: number;
  /** Facing, radians. */
  aim: number;
  speed: number;
  /** 0..1 while an attack winds up, else 0. */
  windup: number;
  venting: boolean;
  timeS: number;
  dt: number;
}

export class EnemyView {
  readonly root = new Container();
  private readonly shadow: Sprite;
  private readonly body: Sprite;
  private readonly flash: Sprite;
  private readonly aura: Sprite;
  private readonly shell: Sprite;
  private readonly shield: Sprite | null;
  private readonly furnace: Sprite | null;
  private readonly art: BodyArt;
  private readonly species: number;
  private age = 0;
  private flashAge = 1;
  private squash = 0;
  private walk = 0;
  private statusTint = 0xffffff;
  private glowColor = 0;
  private glowAlpha = 0;
  private frozen = false;

  constructor(
    species: number,
    art: EnemyArt,
    shadowTex: Texture,
    shellTex: Texture,
    layers: Layers,
  ) {
    this.species = species;
    this.art = art.bodies[species];
    const anchor = { x: this.art.anchorX, y: this.art.anchorY };
    const big = species === Species.Cinderhulk;
    const width = this.art.texture.frame.width;
    this.shadow = new Sprite({ texture: shadowTex, anchor: 0.5, alpha: 0.55 });
    this.shadow.scale.set((width * 0.85) / 64, (width * 0.32) / 32);
    layers.shadows.addChild(this.shadow);
    this.body = new Sprite({ texture: this.art.texture, anchor });
    this.flash = new Sprite({ texture: this.art.texture, anchor, alpha: 0, tint: 0xffffff });
    this.flash.blendMode = 'add';
    this.aura = new Sprite({ texture: this.art.texture, anchor, alpha: 0 });
    this.aura.blendMode = 'add';
    this.shell = new Sprite({ texture: shellTex, anchor: { x: 0.5, y: 0.95 }, visible: false });
    this.shell.scale.set(big ? 3 : Math.max(0.6, width / 90));
    this.furnace = big ? new Sprite({ texture: art.furnace, anchor: 0.5, tint: 0xff9a3a }) : null;
    if (this.furnace) {
      this.furnace.blendMode = 'add';
      this.furnace.position.set(0, -this.art.chest);
    }
    this.shield =
      species === Species.Bulwark
        ? new Sprite({ texture: art.shield, anchor: { x: 0.5, y: 0.85 } })
        : null;
    this.root.addChild(this.body, this.aura, this.flash);
    if (this.furnace) this.root.addChild(this.furnace);
    this.root.addChild(this.shell);
    if (this.shield) layers.actors.addChild(this.shield);
    layers.actors.addChild(this.root);
  }

  /** Height of the body's middle above the feet. */
  get chest(): number {
    return this.art.chest;
  }

  hit(heavy: boolean): void {
    this.flashAge = 0;
    this.squash = heavy ? 1 : 0.6;
  }

  setStatus(tint: number, glowColor: number, glowAlpha: number, frozen: boolean): void {
    this.statusTint = tint;
    this.glowColor = glowColor;
    this.glowAlpha = glowAlpha;
    this.frozen = frozen;
  }

  update(p: EnemyPose): void {
    this.age += p.dt;
    this.flashAge += p.dt;
    this.squash = Math.max(0, this.squash - p.dt * 6);
    if (!this.frozen) this.walk += p.dt * (2 + p.speed / 40);
    const rise = Math.min(1, this.age / 0.35);
    const bob =
      this.species === Species.Hexer
        ? Math.sin(p.timeS * 3 + this.age) * 4 - 10
        : -Math.abs(Math.sin(this.walk)) * Math.min(1, p.speed / 120) * 3;
    const face = Math.cos(p.aim) < 0 ? -1 : 1;
    const sq = this.squash * 0.18;
    this.root.position.set(p.x, p.y);
    this.root.zIndex = p.y;
    this.body.position.set(0, bob);
    this.body.scale.set(face * (1 + sq) * rise, (1 - sq) * rise);
    this.body.alpha = rise;
    this.body.tint = this.statusTint;
    this.flash.position.copyFrom(this.body.position);
    this.flash.scale.copyFrom(this.body.scale);
    this.flash.alpha = this.flashAge < 0.035 ? 1 : this.flashAge < 0.09 ? 0.45 : 0;
    this.aura.position.copyFrom(this.body.position);
    this.aura.scale.copyFrom(this.body.scale);
    if (p.windup > 0) {
      // The tell: a pulsing danger glow that brightens as the attack nears.
      this.aura.tint = DANGER.core;
      this.aura.alpha = 0.25 + 0.5 * p.windup * (0.6 + 0.4 * Math.sin(p.timeS * 30));
    } else {
      this.aura.tint = this.glowColor;
      this.aura.alpha = this.glowAlpha;
    }
    this.shell.visible = this.frozen;
    this.shadow.position.set(p.x, p.y + 2);
    this.shadow.alpha = 0.55 * rise;
    if (this.furnace) {
      const vent = p.venting ? 1 : 0;
      this.furnace.alpha = 0.55 + 0.25 * Math.sin(p.timeS * 4) + vent * 0.4;
      this.furnace.scale.set(1.3 + vent * 1.4 + 0.1 * Math.sin(p.timeS * 9));
      this.furnace.tint = vent ? 0xffe2a0 : 0xff8a3a;
      this.furnace.position.set(0, bob - this.art.chest);
    }
    if (this.shield) {
      const reach = 34;
      this.shield.position.set(p.x + Math.cos(p.aim) * reach, p.y + Math.sin(p.aim) * reach * 0.8);
      this.shield.zIndex = this.shield.position.y + 1;
      this.shield.rotation = p.aim - Math.PI / 2 + Math.PI / 2;
      this.shield.scale.set(Math.abs(Math.sin(p.aim)) * 0.6 + 0.4, 1);
      this.shield.alpha = rise;
    }
  }

  destroy(): void {
    this.shadow.destroy();
    this.shield?.destroy();
    this.root.destroy({ children: true });
  }
}
