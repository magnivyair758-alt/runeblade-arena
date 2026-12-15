/**
 * Presents spells (SPEC §8.1): projectiles, lightning, ground zones, explosions, novas, blinks,
 * reaction popups and bursts, statuses on dummies, Blade Tempest, cast circles and the touch aim
 * indicator. Reads the world; never writes it.
 */

import type { Texture } from 'pixi.js';
import type { QualityTier } from '../config/quality';
import { Element } from '../content/elements';
import { SPELLS, type SpellDef } from '../content/spells';
import { REACTION_KEYS, Reaction, type ReactionId } from '../content/statuses';
import { TUNING } from '../content/tuning';
import { Action, type ActorStore } from '../sim/actors';
import { EventFlag, SimEventType, type SimEvent } from '../sim/events';
import type { World } from '../sim/world';
import { t } from '../ui/i18n';
import type { FxAtlas } from './bake/fx';
import type { SpellArt } from './bake/spellArt';
/** Anything that can show statuses: dummies and enemies. */
export interface Dressable {
  setStatus(tint: number, glowColor: number, glowAlpha: number, frozen: boolean): void;
}
import { ReactionPopups } from './fx/popups';
import { AmbientFx } from './fx/spellAmbient';
import { SpellFx } from './fx/spellEffects';
import { elementColors, FxKit } from './fx/spellFxKit';
import { Lightning } from './lightning';
import { ProjectileView } from './projectileView';
import type { Layers } from './renderApp';
import type { Shake } from './shake';
import { AimIndicator, CastCircle, TempestView } from './spellViews';
import { ZoneView } from './zoneView';

/** Popup colour of each reaction. */
const REACTION_COLOR: Readonly<Record<ReactionId, number>> = {
  [Reaction.Ignition]: 0xffa24a,
  [Reaction.Conduction]: 0xd7b8ff,
  [Reaction.Steam]: 0xe8f0f4,
  [Reaction.Shatter]: 0xbff4ff,
  [Reaction.Douse]: 0x8fb8ff,
  [Reaction.FlashFreeze]: 0xe8fcff,
  [Reaction.Spark]: 0xffd166,
  [Reaction.Wildfire]: 0xff8a3a,
};

/** Height of a body's centre above its feet, for effects. */
const BODY = 40;

export interface AimState {
  /** Spell slot being aimed on touch (0-2), or -1. */
  readonly aimingSpell: number;
  /** Drag angle in radians, NaN for a tap. */
  readonly spellAim: number;
  readonly cancelHover: boolean;
}

export class SpellPresenter {
  readonly kit: FxKit;
  readonly bursts: SpellFx;
  readonly ambient: AmbientFx;
  private readonly world: World;
  private readonly lightning: Lightning;
  private readonly projectiles: ProjectileView;
  private readonly zones: ZoneView;
  private readonly popups: ReactionPopups;
  private readonly tempests: TempestView[] = [];
  private readonly casts: CastCircle[] = [];
  private readonly aim: AimIndicator;

  constructor(
    world: World,
    layers: Layers,
    fx: FxAtlas,
    art: SpellArt,
    softDot: Texture,
    tier: QualityTier,
    shake: Shake,
    fontFamily: string,
  ) {
    this.world = world;
    this.kit = new FxKit(layers, fx, softDot, art.scorch, tier, shake);
    this.bursts = new SpellFx(this.kit);
    this.ambient = new AmbientFx(this.kit);
    this.lightning = new Lightning(layers.fxAdd);
    this.projectiles = new ProjectileView(
      world.projectiles.capacity,
      layers,
      art,
      softDot,
      this.ambient,
    );
    this.zones = new ZoneView(world.zones.capacity, layers, art, this.ambient);
    this.popups = new ReactionPopups(layers.worldUi, fontFamily);
    this.aim = new AimIndicator(layers);
    for (let slot = 0; slot < world.playerActor.length; slot++) {
      this.tempests.push(new TempestView(layers, art.blade, softDot));
      this.casts.push(new CastCircle(layers, fx.ring));
    }
  }

  get particleCount(): number {
    return this.kit.particleCount;
  }

  /** Effects for spell, projectile, zone and reaction events. */
  handleEvent(e: SimEvent): void {
    switch (e.type) {
      case SimEventType.Explosion:
        this.bursts.explosion(e.x, e.y, e.amount, e.element, (e.flags & EventFlag.Heavy) !== 0);
        break;
      case SimEventType.Nova:
        this.bursts.nova(e.x, e.y, e.amount, e.element);
        break;
      case SimEventType.Bolt:
        this.lightning.strike(e.x, e.y - BODY, e.x2, e.y2 - BODY);
        break;
      case SimEventType.Blink:
        this.bursts.blink(e.x, e.y, e.x2, e.y2);
        break;
      case SimEventType.ProjectileEnd:
        if ((e.flags & EventFlag.Heavy) === 0) this.bursts.fizzle(e.x, e.y - 26, e.element);
        break;
      case SimEventType.Reaction: {
        const id = e.amount as ReactionId;
        const color = REACTION_COLOR[id];
        this.popups.show(t(REACTION_KEYS[id]), color, e.x, e.y - 168);
        this.bursts.reaction(
          e.x,
          e.y - BODY,
          color,
          id === Reaction.Ignition || id === Reaction.Shatter,
        );
        if (id === Reaction.Shatter) this.bursts.shatter(e.x, e.y);
        if (id === Reaction.FlashFreeze) this.bursts.nova(e.x, e.y, 70, Element.Frost);
        if (id === Reaction.Douse) this.bursts.elementHit(e.x, e.y - BODY, Element.Tide);
        break;
      }
      case SimEventType.Hit:
        this.bursts.elementHit(e.x, e.y - 26, e.element);
        break;
      default:
        break;
    }
  }

  /** Status look of a dummy: tint, glow and ice shell, plus status particles. */
  dressDummy(
    view: Dressable,
    a: ActorStore,
    i: number,
    x: number,
    y: number,
    frozen: boolean,
    timeS: number,
    dt: number,
  ): void {
    let tint = 0xffffff;
    let glow = 0;
    let glowAlpha = 0;
    if (a.oiled[i] > 0) tint = 0x7a6a58;
    if (a.wet[i] > 0) tint = 0x8ea4c8;
    if (a.chilled[i] > 0) tint = 0xb6e4ff;
    if (a.frozen[i] > 0) tint = 0xd8f4ff;
    if (a.burning[i] > 0) {
      glow = 0xff7a2a;
      glowAlpha = 0.28 + 0.12 * Math.sin(timeS * 23 + i);
    } else if (a.stunned[i] > 0) {
      glow = 0xd7b8ff;
      glowAlpha = 0.5;
    }
    view.setStatus(tint, glow, glowAlpha, a.frozen[i] > 0);
    if (!frozen)
      this.ambient.status(
        x,
        y,
        a.burning[i] > 0,
        a.chilled[i] > 0,
        a.wet[i] > 0,
        a.oiled[i] > 0,
        dt,
      );
  }

  /** Per-frame spell drawing. `fighterAt` gives a slot's interpolated feet, or null. */
  draw(
    alpha: number,
    timeS: number,
    dt: number,
    fighterAt: (slot: number) => { x: number; y: number } | null,
    localSlot: number,
    aim: AimState | null,
  ): void {
    const w = this.world;
    const frozen = w.hitStop > 0;
    this.projectiles.update(w.projectiles, alpha, frozen, timeS, dt);
    this.zones.update(w.zones, frozen, timeS, dt);
    const a = w.actors;
    for (let slot = 0; slot < this.tempests.length; slot++) {
      const at = fighterAt(slot);
      const i = w.playerActor[slot];
      const ult = w.playerLoadout[slot].ultimate;
      this.tempests[slot].update(
        at && ult.kind === 'tempest' ? ult : null,
        w.tempest[slot],
        frozen ? 0 : alpha,
        at ? at.x : 0,
        at ? at.y : 0,
      );
      let progress = -1;
      let element = 0;
      if (at && i >= 0 && a.action[i] === Action.Cast) {
        const spell = SPELLS[a.castSpell[i]] as SpellDef | undefined;
        if (spell) {
          const tick = a.actionTick[i] + (frozen ? 0 : alpha);
          progress =
            tick <= spell.castTicks
              ? tick / spell.castTicks
              : 1 + (tick - spell.castTicks) / Math.max(1, spell.recoveryTicks);
          element = spell.element;
        }
      }
      this.casts[slot].update(progress, element, at ? at.x : 0, at ? at.y : 0, timeS);
    }
    const local = fighterAt(localSlot);
    const li = w.playerActor[localSlot];
    if (aim && aim.aimingSpell >= 0 && local && li >= 0) {
      const spell = w.playerLoadout[localSlot].spells[aim.aimingSpell];
      const angle = Number.isNaN(aim.spellAim) ? (a.aim[li] / 65536) * Math.PI * 2 : aim.spellAim;
      this.aim.draw(spell, local.x, local.y, angle, aim.cancelHover);
    } else {
      this.aim.hide();
    }
    this.lightning.update(dt);
    this.popups.update(dt);
    this.kit.update(dt);
  }

  /** Colour for an element's damage numbers. */
  static numberTint(element: number, heavy: boolean): number | undefined {
    if (element === Element.Physical) return undefined;
    const c = elementColors(element);
    return heavy ? c.core : c.glow;
  }

  /** Ticks in Blade Tempest's full duration, for HUD fill. */
  static tempestTicks(): number {
    return 5 * TUNING.simHz;
  }
}
