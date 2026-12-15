/**
 * Chooses what the music plays from the game state (SPEC §9.3 intensity 0-3): the menu theme
 * behind the menu, calm stems between fights, all stems in a crowded fight, the boss layer while
 * a boss lives.
 */

import type { MusicPlayer } from '../audio/music/player';
import { ActorKind } from '../sim/actors';
import { RunPhase } from '../sim/runState';
import { VersusPhase } from '../sim/versusState';
import type { World } from '../sim/world';
import type { ModeId } from '../ui/menu';

/** Above this many enemies the arpeggio joins. */
const CROWD = 4;

function enemies(world: World): number {
  const a = world.actors;
  let n = 0;
  for (let i = 0; i < a.highWater; i++) if (a.alive[i] === 1 && a.kind[i] === ActorKind.Enemy) n++;
  return n;
}

export function updateMusic(
  music: MusicPlayer,
  world: World,
  mode: ModeId,
  menuOpen: boolean,
): void {
  if (menuOpen) {
    music.setScene('menu', 0, false);
    return;
  }
  switch (mode) {
    case 'training':
      music.setScene('emberForge', 0, false);
      return;
    case 'gauntlet': {
      const run = world.run;
      const boss = run.boss >= 0 && world.actors.alive[run.boss] === 1;
      if (run.phase === RunPhase.Fight) {
        music.setScene('emberForge', boss || enemies(world) > CROWD ? 3 : 2, boss);
      } else if (run.phase === RunPhase.Victory || run.phase === RunPhase.Defeat) {
        music.setScene('emberForge', 0, false);
      } else {
        music.setScene('emberForge', 1, false);
      }
      return;
    }
    case 'battleground': {
      const phase = world.versus.phase;
      music.setScene(
        'emberForge',
        phase === VersusPhase.Fight ? 3 : phase === VersusPhase.MatchEnd ? 0 : 1,
        false,
      );
      return;
    }
  }
}
