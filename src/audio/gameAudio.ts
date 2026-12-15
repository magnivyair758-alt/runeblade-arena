/**
 * Game sound and haptics director: maps simulation events to sounds (stereo position from screen
 * position, +8% pitch per combo step, SPEC Appendix B), reaction stings (SPEC §4.6) and
 * vibration patterns (SPEC §9.4).
 */

import { Element } from '../content/elements';
import { Species } from '../content/enemies';
import { SpellId } from '../content/spells';
import { Reaction } from '../content/statuses';
import type { Haptics } from '../platform/haptics';
import { HAPTIC } from '../platform/haptics';
import { ActorKind } from '../sim/actors';
import { EventFlag, SimEventType, Status, type SimEvent } from '../sim/events';
import type { World } from '../sim/world';
import { playArenaEvent, playHurt } from './arenaAudio';
import type { AudioEngine } from './engine';
import type { SoundId } from './recipes';

/** Arena events loud enough to duck the music. */
const BIG: ReadonlySet<number> = new Set([
  SimEventType.Parried,
  SimEventType.WallHit,
  SimEventType.BossPhase,
]);

/** The sound each spell makes when it takes effect. */
const SPELL_SOUND: Readonly<Record<number, SoundId>> = {
  [SpellId.Fireball]: 'fireCast',
  [SpellId.IceShards]: 'iceShards',
  [SpellId.FrostNova]: 'frostNova',
  [SpellId.Blink]: 'blink',
  [SpellId.TidalWave]: 'tidalWave',
  [SpellId.ManaBurst]: 'manaBurst',
  [SpellId.BladeTempest]: 'tempest',
};

/** Each reaction's sting: the bell motif at its own pitch over the reaction's own layer. */
const STING: Readonly<Record<number, { rate: number; layer: SoundId; layerDb: number }>> = {
  [Reaction.Ignition]: { rate: 0.8, layer: 'fireImpact', layerDb: 3 },
  [Reaction.Conduction]: { rate: 1.12, layer: 'chainLightning', layerDb: 0 },
  [Reaction.Steam]: { rate: 0.9, layer: 'steamHiss', layerDb: 0 },
  [Reaction.Shatter]: { rate: 1.25, layer: 'shatter', layerDb: 2 },
  [Reaction.Douse]: { rate: 0.75, layer: 'splash', layerDb: 0 },
  [Reaction.FlashFreeze]: { rate: 1.33, layer: 'iceHit', layerDb: 2 },
  [Reaction.Spark]: { rate: 1.06, layer: 'spark', layerDb: 0 },
  [Reaction.Wildfire]: { rate: 0.67, layer: 'fireCast', layerDb: 0 },
};

function hitSound(element: number, heavy: boolean): SoundId | null {
  switch (element) {
    case Element.Physical:
      return heavy ? 'hitHeavy' : 'hit';
    case Element.Arcane:
      return 'boltHit';
    case Element.Frost:
      return 'iceHit';
    case Element.Tide:
      return 'splash';
    case Element.Fire:
      return 'hit';
    default:
      // Storm hits are heard through their lightning crack.
      return null;
  }
}

export class GameAudio {
  private readonly audio: AudioEngine;
  private readonly haptics: Haptics;
  private readonly world: World;
  /** Converts a world position to a stereo position in -1..1. */
  private readonly panOf: (worldX: number, worldY: number) => number;
  /** Lowers the music for a moment under a big impact (set by the game). */
  duck: () => void = () => undefined;
  /** Rumbles the active gamepad, if any. */
  private readonly rumble: (ms: number, strong: number, weak: number) => void;

  constructor(
    audio: AudioEngine,
    haptics: Haptics,
    world: World,
    panOf: (worldX: number, worldY: number) => number,
    rumble: (ms: number, strong: number, weak: number) => void,
  ) {
    this.audio = audio;
    this.haptics = haptics;
    this.world = world;
    this.panOf = panOf;
    this.rumble = rumble;
  }

  handleEvent(e: SimEvent): void {
    const pan = this.panOf(e.x, e.y);
    switch (e.type) {
      case SimEventType.Swing: {
        const weapons = this.world.playerWeapon;
        const team = this.world.actors.team[e.actor];
        const combo = team < weapons.length ? weapons[team].combo : null;
        const attack = combo && e.amount < combo.length ? combo[e.amount] : null;
        this.audio.play(attack ? attack.sfx : 'swing', { pan, rate: 1 + 0.08 * e.amount });
        break;
      }
      case SimEventType.Hit: {
        const heavy = (e.flags & EventFlag.Heavy) !== 0;
        const sound = hitSound(e.element, heavy);
        if (sound) this.audio.play(sound, { pan, gainDb: e.flags & EventFlag.Reaction ? -4 : 0 });
        if (e.target >= 0 && e.target === this.world.playerActor[0]) {
          playHurt(this.audio, this.haptics, this.rumble, pan);
        }
        if (heavy && e.element === Element.Physical) {
          this.haptics.vibrate(HAPTIC.heavyHitDealt);
          this.rumble(90, 0.7, 0.4);
        }
        break;
      }
      case SimEventType.Break:
        this.audio.play(
          this.world.actors.kind[e.target] === ActorKind.Enemy ? 'enemyDeath' : 'break',
          {
            pan,
          },
        );
        this.haptics.vibrate(HAPTIC.shatter);
        this.rumble(160, 1, 0.6);
        break;
      case SimEventType.DashStart:
        this.audio.play('dash', { pan });
        break;
      case SimEventType.SpellEffect: {
        const sound = SPELL_SOUND[e.amount] as SoundId | undefined;
        if (sound) this.audio.play(sound, { pan });
        break;
      }
      case SimEventType.Bolt:
        this.audio.play('chainLightning', { pan, gainDb: -2 });
        break;
      case SimEventType.Explosion:
        this.audio.play('fireImpact', { pan, gainDb: e.flags & EventFlag.Heavy ? 2 : 0 });
        this.haptics.vibrate(HAPTIC.explosion);
        this.rumble(120, 0.8, 0.5);
        break;
      case SimEventType.Reaction: {
        this.duck();
        const sting = STING[e.amount] as (typeof STING)[number] | undefined;
        if (!sting) break;
        this.audio.play('sting', { pan, rate: sting.rate });
        this.audio.play(sting.layer, { pan, gainDb: sting.layerDb });
        this.haptics.vibrate(HAPTIC.reaction);
        this.rumble(110, 0.6, 0.6);
        break;
      }
      case SimEventType.Dot:
        this.audio.play('sizzle', { pan });
        break;
      case SimEventType.Status:
        if (e.amount === Status.Frozen) this.audio.play('iceHit', { pan, rate: 0.7 });
        break;
      default:
        if (!playArenaEvent(this.audio, this.haptics, this.rumble, this.world, e, pan)) break;
        if (BIG.has(e.type) || (e.type === SimEventType.Attack && e.amount === Species.Cinderhulk))
          this.duck();
        break;
    }
  }

  footstep(pan: number): void {
    this.audio.play('footstep', { pan });
  }
}
