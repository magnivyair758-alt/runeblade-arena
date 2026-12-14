/**
 * Reaction popups (SPEC §4.6, §8.1): one localized word ("SHATTER!") in the reaction's colour,
 * popping from 1.4x to 1.0x over 120 ms, then rising and fading. Pooled Text objects.
 */

import { Text, type Container } from 'pixi.js';

interface Popup {
  readonly text: Text;
  age: number;
  x: number;
  y: number;
}

const LIFE_S = 1.1;
const POP_S = 0.12;

export class ReactionPopups {
  private readonly items: Popup[] = [];
  private readonly fontFamily: string;

  constructor(layer: Container, fontFamily: string, count = 6) {
    this.fontFamily = fontFamily;
    for (let k = 0; k < count; k++) {
      const text = new Text({
        text: '',
        anchor: 0.5,
        resolution: 2,
        style: {
          fontFamily,
          fontSize: 34,
          fontWeight: '900',
          fill: 0xffffff,
          stroke: { color: 0x120a06, width: 6, join: 'round' },
          dropShadow: { color: 0x000000, alpha: 0.5, blur: 6, distance: 0, angle: 0 },
          // No letter spacing: PixiJS would draw letter by letter and break Hebrew order.
        },
      });
      text.visible = false;
      layer.addChild(text);
      this.items.push({ text, age: LIFE_S, x: 0, y: 0 });
    }
  }

  /**
   * Shows a word; a reaction that repeats within half a second (a chain through a group, a blast
   * lighting two patches) keeps its first popup so the screen does not fill with copies.
   */
  show(word: string, color: number, x: number, y: number): void {
    for (const it of this.items) {
      if (it.age < 0.5 && it.text.text === word) return;
    }
    let pick = this.items[0];
    for (const it of this.items) {
      if (it.age >= LIFE_S) {
        pick = it;
        break;
      }
      if (it.age > pick.age) pick = it;
    }
    // Stack upward when two popups start on the same spot.
    let lift = 0;
    for (const it of this.items) {
      if (it !== pick && it.age < 0.4 && Math.abs(it.x - x) < 120 && Math.abs(it.y - y) < 50)
        lift += 40;
    }
    pick.age = 0;
    pick.x = x;
    pick.y = y - lift;
    pick.text.text = word;
    pick.text.style.fill = color;
    pick.text.visible = true;
  }

  update(dt: number): void {
    for (const it of this.items) {
      if (it.age >= LIFE_S) continue;
      it.age += dt;
      if (it.age >= LIFE_S) {
        it.text.visible = false;
        continue;
      }
      const pop = it.age < POP_S ? 1.4 - 0.4 * (it.age / POP_S) : 1;
      const rise = Math.max(0, it.age - 0.25) * 60;
      it.text.position.set(it.x, it.y - rise);
      it.text.scale.set(pop);
      it.text.alpha = it.age > LIFE_S - 0.35 ? (LIFE_S - it.age) / 0.35 : 1;
    }
  }

  get family(): string {
    return this.fontFamily;
  }
}
