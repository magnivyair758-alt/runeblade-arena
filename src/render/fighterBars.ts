/**
 * Health bars over other fighters in the Battleground, in their team colour, and the downed
 * look of a knocked-out fighter. Sprites of the white texture, scaled; nothing is redrawn.
 */

import { Container, Sprite, Texture } from 'pixi.js';
import { TEAM_STYLES } from '../config/colors';
import type { World } from '../sim/world';

const WIDTH = 64;
const HEIGHT = 7;
/** Above the orb, in world units. */
const LIFT = 94;

interface Bar {
  root: Container;
  back: Sprite;
  lag: Sprite;
  fill: Sprite;
  shown: number;
  lagShown: number;
}

export class FighterBars {
  private readonly bars: Bar[] = [];

  constructor(parent: Container, slots: number) {
    for (let slot = 0; slot < slots; slot++) {
      const root = new Container();
      const back = new Sprite({ texture: Texture.WHITE, tint: 0x0a0a12, alpha: 0.8 });
      back.width = WIDTH + 4;
      back.height = HEIGHT + 4;
      back.position.set(-WIDTH / 2 - 2, -2);
      const lag = new Sprite({ texture: Texture.WHITE, tint: 0xfff3d0 });
      lag.height = HEIGHT;
      lag.position.set(-WIDTH / 2, 0);
      const fill = new Sprite({
        texture: Texture.WHITE,
        tint: TEAM_STYLES[slot]?.color ?? 0xffffff,
      });
      fill.height = HEIGHT;
      fill.position.set(-WIDTH / 2, 0);
      root.addChild(back, lag, fill);
      root.visible = false;
      parent.addChild(root);
      this.bars.push({ root, back, lag, fill, shown: 1, lagShown: 1 });
    }
  }

  /**
   * Places each bar over its fighter (feet given by the renderer). Bars show only in the
   * Battleground, never for the local fighter (the HUD has its health).
   */
  update(
    world: World,
    localSlot: number,
    feet: readonly { readonly x: number; readonly y: number }[],
    shown: readonly boolean[],
    dtS: number,
  ): void {
    const a = world.actors;
    const versus = world.versus.phase !== 0;
    for (let slot = 0; slot < this.bars.length; slot++) {
      const bar = this.bars[slot];
      const i = world.playerActor[slot];
      const visible = versus && slot !== localSlot && shown[slot] && i >= 0 && a.hp[i] > 0;
      bar.root.visible = visible;
      if (!visible) continue;
      const share = Math.max(0, Math.min(1, a.hp[i] / a.maxHp[i]));
      bar.shown = share;
      // The pale "lag" part drains behind the real value, so big hits read at a glance.
      bar.lagShown =
        share > bar.lagShown ? share : bar.lagShown + (share - bar.lagShown) * Math.min(1, dtS * 4);
      bar.fill.width = WIDTH * bar.shown;
      bar.lag.width = WIDTH * bar.lagShown;
      bar.root.position.set(feet[slot].x, feet[slot].y - LIFT);
    }
  }

  destroy(): void {
    for (const bar of this.bars) bar.root.destroy({ children: true });
    this.bars.length = 0;
  }
}
