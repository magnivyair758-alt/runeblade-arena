/**
 * Game sound and haptics director: maps simulation events to sounds (with stereo position from
 * screen position and +8% pitch per combo step, SPEC Appendix B) and vibration patterns.
 */

import type { World } from '../sim/world';
import { EventFlag, SimEventType, type SimEvent } from '../sim/events';
import type { Haptics } from '../platform/haptics';
import { HAPTIC } from '../platform/haptics';
import type { AudioEngine } from './engine';

export class GameAudio {
  private readonly audio: AudioEngine;
  private readonly haptics: Haptics;
  private readonly world: World;
  /** Converts a world x to a stereo position in -1..1. */
  private readonly panOf: (worldX: number, worldY: number) => number;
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
        this.audio.play(heavy ? 'hitHeavy' : 'hit', { pan });
        if (heavy) {
          this.haptics.vibrate(HAPTIC.heavyHitDealt);
          this.rumble(90, 0.7, 0.4);
        }
        break;
      }
      case SimEventType.Break:
        this.audio.play('break', { pan });
        this.haptics.vibrate(HAPTIC.shatter);
        this.rumble(160, 1, 0.6);
        break;
      case SimEventType.DashStart:
        this.audio.play('dash', { pan });
        break;
      default:
        break;
    }
  }

  footstep(pan: number): void {
    this.audio.play('footstep', { pan });
  }
}
