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
    const sides = x > 1;
    const caps = y > 1;
    if (sides) g.rect(0, 0, x, sh).rect(x + w, 0, sw - x - w, sh);
    if (caps) g.rect(x, 0, w, y).rect(x, y + h, w, sh - y - h);
    if (sides || caps) g.fill(BORDER);

    // A thin gilded edge where the border meets the view, with a faint outer echo.
    const edge = (x0: number, y0: number, x1: number, y1: number, offset: number): void => {
      g.moveTo(x0, y0).lineTo(x1, y1);
      g.stroke({ width: 1.5, color: GOLD, alpha: 0.5 });
      const dx = y0 === y1 ? 0 : offset;
      const dy = y0 === y1 ? offset : 0;
      g.moveTo(x0 + dx, y0 + dy).lineTo(x1 + dx, y1 + dy);
      g.stroke({ width: 1, color: GOLD, alpha: 0.16 });
    };
    if (sides) {
      edge(x, 0, x, sh, -4);
      edge(x + w, 0, x + w, sh, 4);
    }
    if (caps) {
      edge(0, y, sw, y, -4);
      edge(0, y + h, sw, y + h, 4);
    }
  }
}
