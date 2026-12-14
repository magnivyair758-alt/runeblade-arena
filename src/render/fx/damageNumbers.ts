/**
 * Damage numbers (SPEC §8.1): bitmap digits that pop from 1.4x to 1.0x over 120 ms, rise and
 * fade; heavy hits are larger and gold; hits on one target within 200 ms merge into one number.
 */

import { Container, Sprite, type Texture } from 'pixi.js';

const POP_S = 0.12;
const LIFE_S = 0.8;
const MERGE_S = 0.2;
const RISE = 46;
const MAX_DIGITS = 4;

interface DamageNumber {
  readonly root: Container;
  readonly digits: Sprite[];
  value: number;
  target: number;
  tint: number;
  age: number;
  x: number;
  y: number;
  size: number;
  active: boolean;
}

export class DamageNumbers {
  private readonly items: DamageNumber[] = [];
  private readonly glyphs: readonly Texture[];

  constructor(layer: Container, glyphs: readonly Texture[], capacity = 24) {
    this.glyphs = glyphs;
    for (let n = 0; n < capacity; n++) {
      const root = new Container({ visible: false });
      const digits: Sprite[] = [];
      for (let d = 0; d < MAX_DIGITS; d++) {
        const s = new Sprite({ texture: glyphs[0], anchor: 0.5 });
        digits.push(s);
        root.addChild(s);
      }
      layer.addChild(root);
      this.items.push({
        root,
        digits,
        value: 0,
        target: -1,
        tint: 0xfff4e0,
        age: 0,
        x: 0,
        y: 0,
        size: 1,
        active: false,
      });
    }
  }

  /** `tint` colours the number (element hits); heavy hits default to gold. */
  show(target: number, amount: number, x: number, y: number, heavy: boolean, tint?: number): void {
    let item = this.items.find((n) => n.active && n.target === target && n.age < MERGE_S);
    if (item) {
      item.value += amount;
      item.age = 0;
    } else {
      item =
        this.items.find((n) => !n.active) ?? this.items.reduce((a, b) => (a.age > b.age ? a : b));
      item.active = true;
      item.value = amount;
      item.target = target;
      item.age = 0;
      item.x = x;
      item.y = y;
    }
    item.size = heavy ? 1.35 : 1;
    item.tint = tint ?? (heavy ? 0xffc84a : 0xfff4e0);
    this.layout(item);
  }

  update(dt: number): void {
    for (const n of this.items) {
      if (!n.active) continue;
      n.age += dt;
      if (n.age >= LIFE_S) {
        n.active = false;
        n.root.visible = false;
        continue;
      }
      const pop = n.age < POP_S ? 1.4 - 0.4 * (n.age / POP_S) : 1;
      const rise = RISE * (1 - Math.pow(1 - n.age / LIFE_S, 2));
      n.root.scale.set(pop * n.size * 0.62);
      n.root.position.set(n.x, n.y - rise);
      n.root.alpha = n.age > LIFE_S - 0.3 ? (LIFE_S - n.age) / 0.3 : 1;
    }
  }

  private layout(n: DamageNumber): void {
    const text = String(Math.min(9999, Math.round(n.value)));
    const advance = 19;
    const start = -((text.length - 1) * advance) / 2;
    for (let d = 0; d < MAX_DIGITS; d++) {
      const s = n.digits[d];
      if (d >= text.length) {
        s.visible = false;
        continue;
      }
      s.visible = true;
      s.texture = this.glyphs[text.charCodeAt(d) - 48];
      s.tint = n.tint;
      s.position.set(start + d * advance, 0);
    }
    n.root.visible = true;
    n.root.zIndex = 1;
  }
}
