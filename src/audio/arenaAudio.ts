/**
 * Sounds and haptics for arena events: guard, parry, wall impacts, enemies, the boss, Gauntlet
 * rooms and Battleground rounds. Called by GameAudio for the events it does not handle itself.
 */

import { Species } from '../content/enemies';
import type { Haptics } from '../platform/haptics';
import { HAPTIC } from '../platform/haptics';
import { SimEventType, type SimEvent } from '../sim/events';
import { RunPhase } from '../sim/runState';
import { VersusPhase } from '../sim/versusState';
import type { World } from '../sim/world';
import type { AudioEngine } from './engine';

export type Rumble = (ms: number, strong: number, weak: number) => void;

/** Plays the sound for one arena event; returns false for events it does not know. */
export function playArenaEvent(
  audio: AudioEngine,
  haptics: Haptics,
  rumble: Rumble,
  world: World,
  e: SimEvent,
  pan: number,
): boolean {
  const local = world.playerActor[0];
  switch (e.type) {
    case SimEventType.Parried:
      audio.play('parry', { pan });
      if (e.actor === local) {
        haptics.vibrate(HAPTIC.parry);
        rumble(120, 0.4, 1);
      }
      return true;
    case SimEventType.Blocked:
      audio.play('block', { pan });
      return true;
    case SimEventType.WallHit:
      audio.play('wallHit', { pan, gainDb: e.amount > 900 ? 2 : 0 });
      haptics.vibrate(HAPTIC.wallHit);
      rumble(110, 0.9, 0.3);
      return true;
    case SimEventType.Windup:
      if (e.amount === Species.Cinderhulk) audio.play('bossRoar', { pan, gainDb: -8, rate: 1.4 });
      else if (e.amount === Species.Sparkling) audio.play('fuse', { pan });
      else audio.play('enemyWindup', { pan, rate: e.amount === Species.Bulwark ? 0.75 : 1 });
      return true;
    case SimEventType.Attack:
      if (e.amount === Species.Cinderhulk) {
        audio.play('bossSlam', { pan });
        haptics.vibrate(HAPTIC.bossSlam);
        rumble(260, 1, 0.8);
      } else audio.play('enemyStrike', { pan, rate: e.amount === Species.Bulwark ? 0.7 : 1 });
      return true;
    case SimEventType.SpawnMark:
      audio.play('spawnPortal', { pan, rate: e.amount === Species.Cinderhulk ? 0.5 : 1 });
      return true;
    case SimEventType.BossPhase:
      audio.play('bossRoar', { pan });
      haptics.vibrate(HAPTIC.bossSlam);
      rumble(500, 1, 1);
      return true;
    case SimEventType.BossVent:
      audio.play('steamHiss', { pan, rate: 0.6, gainDb: 3 });
      return true;
    case SimEventType.RunPhase:
      if (e.amount === RunPhase.Clear) audio.play('roomClear');
      else if (e.amount === RunPhase.Victory) audio.play('victory');
      else if (e.amount === RunPhase.Defeat) {
        audio.play('defeat');
        haptics.vibrate(HAPTIC.defeat);
      }
      return true;
    case SimEventType.Wave:
      if (e.amount > 1) audio.play('roundStart', { rate: 1.5, gainDb: -6 });
      return true;
    case SimEventType.BoonTaken:
      audio.play('boonPick');
      return true;
    case SimEventType.VersusPhase:
      if (e.amount === VersusPhase.Intro) audio.play('roundStart');
      else if (e.amount === VersusPhase.MatchEnd) {
        const won = world.versus.wins[0] >= world.versus.wins.reduce((m, w) => Math.max(m, w), 0);
        audio.play(won ? 'victory' : 'defeat');
      } else if (e.amount === VersusPhase.RoundEnd) audio.play('roomClear', { rate: 0.8 });
      return true;
    default:
      return false;
  }
}

/** The local player was hit: a body thud under the hit sound, and a buzz. */
export function playHurt(audio: AudioEngine, haptics: Haptics, rumble: Rumble, pan: number): void {
  audio.play('hurt', { pan });
  haptics.vibrate(HAPTIC.hitTaken);
  rumble(80, 0.5, 0.5);
}
