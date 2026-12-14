/**
 * Screen-space framing: the vignette over the gameplay view, and the decorative border that fills
 * any screen area outside the fixed 1920x1080 view (SPEC §7.1), so wider or taller screens never
 * show extra tactical space.
 */

import { Container, Graphics, Sprite, type Texture } from 'pixi.js';
import type { ViewportFit } from './viewport';

const BORDER = 0x06050b;
const GOLD = 0xe9c46a;

export class ScreenFrame {
  private readonly vignette: Sprite;
  private readonly border = new Graphics();
  private readonly root = new Container({ label: 'frame' });

  constructor(layer: Container, vignette: Texture) {
    this.vignette = new Sprite({ texture: vignette });
    this.root.addChild(this.vignette, this.border);
    layer.addChild(this.root);
  }

  /** Redraws for a new screen size; call on resize only. */
  layout(fit: ViewportFit): void {
    const { screenW: sw, screenH: sh, viewX: x, viewY: y, viewW: w, viewH: h } = fit;
    this.vignette.position.set(x, y);
    this.vignette.setSize(w, h);

    const g = this.border.clear();
    const bars: [number, number, number, number][] = [
      [0, 0, x, sh],
      [x + w, 0, sw - x - w, sh],
      [x, 0, w, y],
      [x, y + h, w, sh - y - h],
    ];
    for (const [bx, by, bw, bh] of bars) if (bw > 0.5 && bh > 0.5) g.rect(bx, by, bw, bh);
    g.fill(BORDER);

    // A thin gilded edge and corner gems where the border meets the view.
    const sides = x > 1 || y > 1;
    if (!sides) return;
    g.rect(x - 1, y - 1, w + 2, h + 2).stroke({ width: 1.5, color: GOLD, alpha: 0.55 });
    g.rect(x - 5, y - 5, w + 10, h + 10).stroke({ width: 1, color: GOLD, alpha: 0.18 });
    const gem = 6;
    for (const [cx, cy] of [
      [x, y],
      [x + w, y],
      [x, y + h],
      [x + w, y + h],
    ] as const) {
      g.poly([cx, cy - gem, cx + gem, cy, cx, cy + gem, cx - gem, cy]).fill({
        color: GOLD,
        alpha: 0.85,
      });
    }
  }
}
