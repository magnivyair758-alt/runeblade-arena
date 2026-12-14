/**
 * Spell views tied to a fighter: Blade Tempest's orbiting blades, the rune circle drawn under a
 * caster while a spell charges, and the touch aiming indicator (ground line, area or landing
 * point in the spell's colour; grey over the cancel zone), SPEC §5.3, §8.1, §10.3.
 */

import { Container, Graphics, Sprite, type Texture } from 'pixi.js';
import type { SpellDef, TempestSpell } from '../content/spells';
import { TUNING } from '../content/tuning';
import { elementColors } from './fx/spellFxKit';
import type { Layers } from './renderApp';

const MAX_BLADES = 8;

export class TempestView {
  private readonly root = new Container();
  private readonly blades: Sprite[] = [];
  private readonly glows: Sprite[] = [];

  constructor(layers: Layers, blade: Texture, softDot: Texture) {
    for (let b = 0; b < MAX_BLADES; b++) {
      const glow = new Sprite({ texture: softDot, anchor: 0.5, tint: 0xffd98a, alpha: 0.55 });
      glow.blendMode = 'add';
      glow.scale.set(1.3);
      const s = new Sprite({ texture: blade, anchor: 0.5 });
      s.blendMode = 'add';
      this.root.addChild(glow, s);
      this.glows.push(glow);
      this.blades.push(s);
    }
    this.root.visible = false;
    layers.fxAdd.addChild(this.root);
  }

  /** `ticksLeft` of the tempest (0 hides it), plus the tick fraction for smooth motion. */
  update(s: TempestSpell | null, ticksLeft: number, alpha: number, x: number, y: number): void {
    if (!s || ticksLeft <= 0) {
      this.root.visible = false;
      return;
    }
    this.root.visible = true;
    const total = s.durationS * TUNING.simHz;
    const elapsed = total - ticksLeft + alpha;
    const turn = (elapsed * s.spin * Math.PI * 2) / TUNING.simHz;
    // Blades fly out at the start and fold in for the last half second.
    const open = Math.min(1, elapsed / 10, ticksLeft / 30);
    for (let b = 0; b < MAX_BLADES; b++) {
      const on = b < s.blades;
      this.blades[b].visible = on;
      this.glows[b].visible = on;
      if (!on) continue;
      const a = turn + (b / s.blades) * Math.PI * 2;
      const r = s.orbitRadius * open;
      const bx = x + Math.cos(a) * r;
      const by = y - 26 + Math.sin(a) * r * 0.9;
      this.blades[b].position.set(bx, by);
      this.blades[b].rotation = a + Math.PI / 2;
      this.glows[b].position.set(bx, by);
    }
  }
}

export class CastCircle {
  private readonly sprite: Sprite;

  constructor(layers: Layers, ring: Texture) {
    this.sprite = new Sprite({ texture: ring, anchor: 0.5, visible: false });
    this.sprite.blendMode = 'add';
    layers.groundGlow.addChild(this.sprite);
  }

  /** progress: 0..1 while charging, 1..2 while recovering, < 0 hidden. */
  update(progress: number, element: number, x: number, y: number, timeS: number): void {
    if (progress < 0) {
      this.sprite.visible = false;
      return;
    }
    const c = elementColors(element);
    this.sprite.visible = true;
    this.sprite.tint = c.core;
    this.sprite.position.set(x, y + 2);
    const grow = Math.min(1, progress);
    this.sprite.scale.set(0.45 + 0.5 * grow, (0.45 + 0.5 * grow) * 0.42);
    this.sprite.rotation = timeS * 2;
    this.sprite.alpha = progress <= 1 ? 0.35 + 0.6 * grow : Math.max(0, 2 - progress) * 0.9;
  }
}

export class AimIndicator {
  private readonly g = new Graphics();

  constructor(layers: Layers) {
    this.g.blendMode = 'add';
    layers.groundGlow.addChild(this.g);
  }

  hide(): void {
    this.g.clear();
  }

  draw(spell: SpellDef, x: number, y: number, angle: number, cancel: boolean): void {
    const color = cancel ? 0x8a8a8a : elementColors(spell.element).core;
    const g = this.g.clear();
    const dx = Math.cos(angle);
    const dy = Math.sin(angle);
    const line = (len: number, width: number): void => {
      g.moveTo(x + dx * 30, y + dy * 30)
        .lineTo(x + dx * len, y + dy * len)
        .stroke({ width, color, alpha: 0.55, cap: 'round' });
    };
    switch (spell.kind) {
      case 'projectile':
        line(spell.range, spell.radius * 1.6);
        g.circle(
          x + dx * spell.range,
          y + dy * spell.range,
          Math.max(16, spell.explodeRadius),
        ).stroke({ width: 3, color, alpha: 0.7 });
        break;
      case 'chain':
        line(spell.range, 6);
        g.circle(x + dx * spell.range, y + dy * spell.range, 22).stroke({
          width: 3,
          color,
          alpha: 0.7,
        });
        break;
      case 'wave': {
        const nx = -dy * spell.halfWidth;
        const ny = dx * spell.halfWidth;
        const fx = x + dx * spell.range;
        const fy = y + dy * spell.range;
        g.poly([x + nx, y + ny, fx + nx, fy + ny, fx - nx, fy - ny, x - nx, y - ny])
          .fill({ color, alpha: 0.16 })
          .stroke({ width: 3, color, alpha: 0.6 });
        break;
      }
      case 'blink':
        line(spell.distance, 5);
        g.circle(x + dx * spell.distance, y + dy * spell.distance, 26)
          .fill({ color, alpha: 0.2 })
          .stroke({ width: 3, color, alpha: 0.8 });
        break;
      case 'nova':
        g.ellipse(x, y, spell.radius, spell.radius * 0.9)
          .fill({ color, alpha: 0.12 })
          .stroke({ width: 3, color, alpha: 0.7 });
        break;
      case 'tempest':
        g.circle(x, y, spell.orbitRadius).stroke({ width: 3, color, alpha: 0.6 });
        break;
    }
  }
}
