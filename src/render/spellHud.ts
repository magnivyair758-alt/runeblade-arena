/**
 * Spell HUD (SPEC §8.1 "UI juice", §10.3, §13.2): spell, skill and ultimate icons with radial
 * cooldown wipes and a shine when ready, and the ultimate's fill ring. A bar at the bottom for
 * keyboard and gamepad (with key glyphs), or buttons in an arc around Attack on touch, with the
 * cancel zone while a spell is being aimed.
 */

import { Container, Graphics, Sprite, Text, type Texture } from 'pixi.js';
import type { InputDevice } from '../input/types';
import type { ButtonSpot } from '../input/touchButtons';

/** Slots: 0-2 spells, 3 weapon skill, 4 ultimate. */
export const HUD_SLOTS = 5;
const ULT = 4;
const ICON_PX = 96;
const BAR_SIZE = 60;
const BAR_GAP = 14;

export interface SpellHudState {
  device: InputDevice;
  /** Icon per slot, null for an empty slot (no weapon skill). */
  readonly icons: (Texture | null)[];
  /** Cooldown left per slot, 0..1 (ultimate: 1 - meter). */
  readonly cooldown: number[];
  ultimateActive: boolean;
  /** Key glyph per slot for the current device. */
  readonly keys: string[];
  safeBottom: number;
  /** Touch button positions (spells 0-2, ultimate) and aiming state. */
  spells: readonly ButtonSpot[];
  ultimate: ButtonSpot;
  cancelZone: ButtonSpot;
  aimingSpell: number;
  cancelHover: boolean;
}

interface Slot {
  readonly icon: Sprite;
  readonly shine: Sprite;
  readonly key: Text;
  ready: boolean;
  shineAge: number;
}

export class SpellHud {
  private readonly root = new Container();
  private readonly slots: Slot[] = [];
  private readonly wipes = new Graphics();
  private readonly cancel = new Graphics();
  private readonly fontFamily: string;

  constructor(layer: Container, softDot: Texture, fontFamily: string) {
    this.fontFamily = fontFamily;
    for (let k = 0; k < HUD_SLOTS; k++) {
      const icon = new Sprite({ anchor: 0.5 });
      const shine = new Sprite({ texture: softDot, anchor: 0.5, alpha: 0 });
      shine.blendMode = 'add';
      const key = new Text({
        text: '',
        anchor: 0.5,
        resolution: 2,
        style: {
          fontFamily,
          fontSize: 13,
          fontWeight: '800',
          fill: 0xfff3da,
          stroke: { color: 0x0a0812, width: 4, join: 'round' },
        },
      });
      this.root.addChild(icon, shine, key);
      this.slots.push({ icon, shine, key, ready: true, shineAge: 1 });
    }
    this.root.addChild(this.wipes, this.cancel);
    layer.addChild(this.root);
  }

  update(s: SpellHudState, screenW: number, screenH: number, dt: number): void {
    const touch = s.device === 'touch';
    const g = this.wipes.clear();
    this.cancel.clear();
    const present: number[] = [];
    for (let k = 0; k < HUD_SLOTS; k++) if (s.icons[k]) present.push(k);
    const barW = present.length * BAR_SIZE + (present.length - 1) * BAR_GAP;
    let bx = screenW / 2 - barW / 2 + BAR_SIZE / 2;
    const by = screenH - s.safeBottom - 16 - BAR_SIZE / 2;

    for (let k = 0; k < HUD_SLOTS; k++) {
      const slot = this.slots[k];
      const tex = s.icons[k];
      // On touch the weapon skill has no button yet; the bar shows everything.
      const visible = tex !== null && (!touch || k !== 3);
      slot.icon.visible = visible;
      slot.key.visible = visible && !touch;
      slot.shine.visible = visible;
      if (!tex || !visible) continue;
      slot.icon.texture = tex;
      let x: number;
      let y: number;
      let r: number;
      let pressed = false;
      if (touch) {
        const spot = k === ULT ? s.ultimate : s.spells[k];
        x = spot.x;
        y = spot.y;
        r = spot.r;
        pressed = spot.pressed;
      } else {
        x = bx;
        y = by;
        r = BAR_SIZE / 2;
        bx += BAR_SIZE + BAR_GAP;
      }
      const scale = ((r + 3) * 2) / ICON_PX;
      slot.icon.position.set(x, y);
      slot.icon.scale.set(scale * (pressed ? 0.94 : 1));
      const cd = Math.max(0, Math.min(1, s.cooldown[k]));
      const ready = k === ULT ? cd === 0 && !s.ultimateActive : cd === 0;
      slot.icon.alpha = ready ? 1 : k === ULT ? 0.75 : 0.6;
      slot.icon.tint = touch && k === s.aimingSpell ? 0xfff2d0 : 0xffffff;
      if (ready && !slot.ready) slot.shineAge = 0;
      slot.ready = ready;
      slot.shineAge += dt;
      slot.shine.position.set(x, y);
      slot.shine.scale.set((r * 3) / 32);
      slot.shine.alpha = slot.shineAge < 0.35 ? 0.9 * (1 - slot.shineAge / 0.35) : 0;
      if (k === ULT) {
        // Fill ring: gold arc for the meter, pulsing when full; dark wipe while it is in use.
        const fill = 1 - cd;
        const start = -Math.PI / 2;
        g.arc(x, y, r + 4, start, start + fill * Math.PI * 2).stroke({
          width: 4,
          color: 0xe9c46a,
          alpha: 0.95,
        });
        if (ready) {
          const pulse = 0.5 + 0.5 * Math.sin(slot.shineAge * 6);
          g.circle(x, y, r + 7).stroke({ width: 2, color: 0xfff2c0, alpha: 0.4 + 0.4 * pulse });
        }
        if (s.ultimateActive) g.circle(x, y, r).fill({ color: 0x07060d, alpha: 0.45 });
      } else if (cd > 0) {
        const start = -Math.PI / 2;
        g.moveTo(x, y)
          .arc(x, y, r, start, start + cd * Math.PI * 2)
          .lineTo(x, y)
          .fill({ color: 0x07060d, alpha: 0.6 });
      }
      if (!touch) {
        if (slot.key.text !== s.keys[k]) slot.key.text = s.keys[k];
        slot.key.position.set(x, y + r + 2);
      }
    }

    if (touch && s.aimingSpell >= 0) {
      const c = s.cancelZone;
      const color = s.cancelHover ? 0xffffff : 0xc9c3d6;
      const alpha = s.cancelHover ? 0.95 : 0.6;
      const arm = c.r * 0.42;
      this.cancel
        .circle(c.x, c.y, c.r)
        .fill({ color: 0x0b0914, alpha: s.cancelHover ? 0.75 : 0.5 })
        .stroke({ width: 2.5, color, alpha })
        .moveTo(c.x - arm, c.y - arm)
        .lineTo(c.x + arm, c.y + arm)
        .moveTo(c.x + arm, c.y - arm)
        .lineTo(c.x - arm, c.y + arm)
        .stroke({ width: 3.5, color, alpha, cap: 'round' });
    }
  }

  get family(): string {
    return this.fontFamily;
  }
}
