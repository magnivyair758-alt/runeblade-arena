/**
 * Visual feedback for arena events: enemy spawns and deaths, the boss, guard, parry and wall
 * impacts. GameRenderer passes the events it does not draw itself.
 */

import { Element } from '../content/elements';
import { Species } from '../content/enemies';
import { angleToRadians } from '../core/dmath';
import { ActorKind } from '../sim/actors';
import { SimEventType, type SimEvent } from '../sim/events';
import type { FxDirector } from './fx/effects';
import type { HazardView } from './hazardView';
import type { Shake } from './shake';
import type { SpellPresenter } from './spellPresenter';

/** Height above the feet where blows land. */
const CHEST = 26;

export interface ArenaFx {
  readonly effects: FxDirector;
  readonly spells: SpellPresenter;
  readonly shake: Shake;
  readonly hazards: HazardView;
}

/** Draws the feedback for one event; false if the event is not an arena event. */
export function arenaFeedback(fx: ArenaFx, e: SimEvent): boolean {
  switch (e.type) {
    case SimEventType.SpawnMark:
      fx.hazards.portal(e.x, e.y);
      return true;
    case SimEventType.Spawned:
      fx.spells.bursts.fizzle(e.x, e.y - 30, Element.Fire);
      return true;
    case SimEventType.Break:
      if (e.element === ActorKind.Enemy) {
        // The body crumbles into embers; the boss goes up like a forge.
        const boss = e.amount === Species.Cinderhulk;
        fx.spells.bursts.explosion(e.x, e.y - 30, boss ? 220 : 46, Element.Fire, boss);
      } else if (e.element === ActorKind.Barrel) {
        fx.shake.add(0.3);
      }
      fx.spells.handleEvent(e);
      return true;
    case SimEventType.Attack:
      if (e.amount === Species.Cinderhulk) fx.shake.add(0.55);
      else if (e.amount === Species.Bulwark) fx.shake.add(0.2);
      return true;
    case SimEventType.BossPhase:
      fx.shake.add(0.8);
      fx.shake.punch(0.08);
      fx.spells.bursts.nova(e.x, e.y, 240, Element.Fire);
      return true;
    case SimEventType.Parried:
      // A white ring of light and a hard punch: the best moment in a duel.
      fx.spells.bursts.reaction(e.x, e.y - CHEST, 0xfff6e0, true);
      fx.effects.burst(e.x, e.y - CHEST);
      fx.shake.add(0.35);
      fx.shake.punch(0.05);
      return true;
    case SimEventType.Blocked:
      fx.effects.burst(e.x, e.y - CHEST);
      fx.shake.add(0.08);
      return true;
    case SimEventType.WallHit:
      fx.effects.impact(e.x, e.y - 30, angleToRadians(e.angle), true, false);
      fx.shake.add(e.amount > 900 ? 0.5 : 0.3);
      return true;
    default:
      return false;
  }
}
