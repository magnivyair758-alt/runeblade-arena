/**
 * The arena behind the fight: the baked floor and sigil (rebaked when the arena changes), the
 * drifting motes, and the room's furniture: raised iron blocks that sort with actors, braziers
 * with their fire and light, and rising forge embers (SPEC §6.2, §7).
 */

import { Graphics, Sprite, type Container, type Texture } from 'pixi.js';
import type { ArenaDef } from '../content/arenas';
import { AmbientMotes } from './ambient';
import type { EnemyArt } from './bake/enemies';
import { bakeArenaFloor } from './bake/floor';
import type { AmbientFx } from './fx/spellAmbient';
import type { Layers } from './renderApp';

/** How high a block's top face sits above its footprint, in world units. */
const BLOCK_LIFT = 40;

export class ArenaBackdrop {
  private readonly layers: Layers;
  private readonly floorResolution: number;
  private readonly softDot: Texture;
  private readonly art: EnemyArt;
  private readonly ambient: AmbientFx;
  private floorSprites: Sprite[] = [];
  private sigil: Sprite | null = null;
  private motes: AmbientMotes | null = null;
  /** Blocks and braziers, placed straight in the actors layer so they sort with bodies. */
  private pieces: Container[] = [];
  private glows: Sprite[] = [];
  private bakedId = '';
  private furnished: ArenaDef | null = null;
  private arena: ArenaDef | null = null;

  constructor(
    layers: Layers,
    floorResolution: number,
    softDot: Texture,
    art: EnemyArt,
    ambient: AmbientFx,
  ) {
    this.layers = layers;
    this.floorResolution = floorResolution;
    this.softDot = softDot;
    this.art = art;
    this.ambient = ambient;
  }

  /** Rebuilds what changed since the last frame's arena. */
  sync(arena: ArenaDef): void {
    this.arena = arena;
    if (arena.id !== this.bakedId) this.bake(arena);
    if (arena !== this.furnished) this.furnish(arena);
  }

  private bake(arena: ArenaDef): void {
    this.bakedId = arena.id;
    for (const s of this.floorSprites) s.destroy();
    this.floorSprites = [];
    this.sigil?.destroy();
    const floor = bakeArenaFloor(arena, this.floorResolution);
    for (const chunk of floor.chunks) {
      const sprite = new Sprite(chunk.texture);
      sprite.position.set(chunk.x, chunk.y);
      this.layers.floor.addChild(sprite);
      this.floorSprites.push(sprite);
    }
    this.sigil = new Sprite({ texture: floor.sigilGlow, anchor: 0.5, tint: arena.palette.rune });
    this.sigil.blendMode = 'add';
    this.sigil.position.set(arena.width / 2, arena.height / 2);
    this.layers.groundGlow.addChildAt(this.sigil, 0);
    if (!this.motes) {
      this.motes = new AmbientMotes(
        this.layers.fxAdd,
        this.softDot,
        arena.palette.mote,
        { x: 0, y: 0, width: arena.width, height: arena.height },
        48,
        arena.artSeed ^ 0x707e,
      );
    } else {
      this.motes.recolor(arena.palette.mote);
    }
  }

  private furnish(arena: ArenaDef): void {
    this.furnished = arena;
    for (const c of this.pieces) c.destroy();
    this.pieces = [];
    for (const g of this.glows) g.destroy();
    this.glows = [];
    const rim = arena.palette.rim;
    for (const b of arena.blocks) {
      const g = new Graphics();
      // Shadow, front face, top face, rim light, rivets.
      g.rect(b.x + 6, b.y + 8, b.w, b.h).fill({ color: 0x000000, alpha: 0.45 });
      g.rect(b.x, b.y + b.h - BLOCK_LIFT, b.w, BLOCK_LIFT).fill({ color: 0x16121a });
      g.rect(b.x, b.y - BLOCK_LIFT, b.w, b.h).fill({ color: 0x2c2628 });
      g.rect(b.x, b.y - BLOCK_LIFT, b.w, b.h).stroke({ width: 3, color: rim, alpha: 0.55 });
      g.moveTo(b.x + 6, b.y - BLOCK_LIFT + 6)
        .lineTo(b.x + b.w - 6, b.y - BLOCK_LIFT + 6)
        .stroke({ width: 2, color: 0xffffff, alpha: 0.12 });
      for (const [rx, ry] of [
        [10, 10],
        [b.w - 10, 10],
        [10, b.h - 10],
        [b.w - 10, b.h - 10],
      ] as const) {
        g.circle(b.x + rx, b.y - BLOCK_LIFT + ry, 3).fill({ color: 0x77665c });
      }
      g.zIndex = b.y + b.h;
      this.layers.actors.addChild(g);
      this.pieces.push(g);
    }
    for (const p of arena.braziers) {
      const s = new Sprite({ texture: this.art.brazier, anchor: { x: 0.5, y: 0.95 } });
      s.position.set(p.x, p.y);
      s.zIndex = p.y;
      this.layers.actors.addChild(s);
      this.pieces.push(s);
      const glow = new Sprite({ texture: this.softDot, anchor: 0.5, tint: 0xff8a3a, alpha: 0.4 });
      glow.blendMode = 'add';
      glow.scale.set(9);
      glow.position.set(p.x, p.y - 50);
      this.layers.groundGlow.addChild(glow);
      this.glows.push(glow);
    }
  }

  update(
    timeS: number,
    dtS: number,
    frozen: boolean,
    left: number,
    top: number,
    w: number,
    h: number,
  ): void {
    if (this.sigil) this.sigil.alpha = 0.62 + 0.14 * Math.sin(timeS * 1.3);
    this.motes?.update(timeS, dtS);
    for (const s of this.floorSprites) {
      s.visible = s.x < left + w && s.x + s.width > left && s.y < top + h && s.y + s.height > top;
    }
    const arena = this.arena;
    if (!arena) return;
    this.glows.forEach((g, k) => {
      g.alpha = 0.32 + 0.08 * Math.sin(timeS * 7 + k * 1.7) + 0.05 * Math.sin(timeS * 13 + k);
    });
    if (frozen) return;
    for (const p of arena.braziers) this.ambient.fire(p.x, p.y - 58, 14, dtS);
  }
}
