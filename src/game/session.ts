/**
 * The current game: which mode is running, the local player's loadout and the bots. Starting a
 * mode resets the world between ticks (like a menu choice); nothing here runs inside a tick.
 */

import { FORGE_PIT, TRAINING_SANCTUM } from '../content/arenas';
import { ELEMENTALIST, SPELLBLADE, STORMCALLER, type Loadout } from '../content/loadouts';
import type { InputFrame } from '../core/inputFrame';
import { clearInputFrame } from '../core/inputFrame';
import { startGauntlet } from '../sim/systems/run';
import { startBattleground } from '../sim/systems/versus';
import {
  resetWorld,
  setLoadout,
  spawnArenaDummies,
  spawnPlayerFighter,
  type World,
} from '../sim/world';
import type { ModeId } from '../ui/menu';
import { FighterBot, type Difficulty } from './bots';

const BOT_LOADOUTS: readonly Loadout[] = [ELEMENTALIST, STORMCALLER, SPELLBLADE];

export class Session {
  mode: ModeId = 'training';
  loadout: Loadout = SPELLBLADE;
  difficulty: Difficulty = 'normal';
  private bots: FighterBot[] = [];
  private seed = 1;

  constructor(private readonly world: World) {}

  /** Resets the world into a mode. */
  start(mode: ModeId): void {
    const world = this.world;
    this.mode = mode;
    this.bots = [];
    this.seed = (this.seed * 1103515245 + 12345) >>> 0;
    switch (mode) {
      case 'training':
        resetWorld(world, TRAINING_SANCTUM, true);
        spawnPlayerFighter(world, 0);
        spawnArenaDummies(world);
        setLoadout(world, 0, this.loadout);
        break;
      case 'gauntlet':
        resetWorld(world, TRAINING_SANCTUM, false);
        spawnPlayerFighter(world, 0);
        setLoadout(world, 0, this.loadout);
        startGauntlet(world);
        break;
      case 'battleground':
        resetWorld(world, FORGE_PIT, false);
        for (let slot = 0; slot < 4; slot++) spawnPlayerFighter(world, slot);
        setLoadout(world, 0, this.loadout);
        for (let slot = 1; slot < 4; slot++) {
          setLoadout(world, slot, BOT_LOADOUTS[(slot + this.seed) % BOT_LOADOUTS.length]);
          this.bots.push(new FighterBot(slot, this.difficulty, this.seed + slot * 7919));
        }
        startBattleground(world);
        break;
    }
  }

  /** The player switched loadout: Training applies it at once, other modes on the next start. */
  setLoadout(loadout: Loadout): void {
    this.loadout = loadout;
    if (this.mode === 'training') setLoadout(this.world, 0, loadout);
  }

  /** Fills the bots' input frames for this tick (other slots are left empty). */
  fillInputs(frames: readonly InputFrame[]): void {
    for (let slot = 1; slot < frames.length; slot++) clearInputFrame(frames[slot]);
    for (const bot of this.bots) {
      frames[bot.slot].tick = this.world.tick;
      bot.think(this.world, frames[bot.slot]);
    }
  }
}
