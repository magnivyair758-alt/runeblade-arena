/**
 * What the debug tools can see. Dev, debug and preview builds only: production builds never
 * import src/debug (main.ts loads it behind the __DEBUG__ flag, which the bundler removes).
 */

import type { AudioEngine } from '../audio/engine';
import type { MusicPlayer } from '../audio/music/player';
import type { LoadoutButton } from '../ui/loadoutButton';
import type { QualityTier } from '../config/quality';
import type { FrameStats } from '../core/frameStats';
import type { InputFrame } from '../core/inputFrame';
import type { FixedStepLoop } from '../core/loop';
import type { RafDriver } from '../core/raf';
import type { InputManager } from '../input/inputManager';
import type { DeviceInfo } from '../platform/device';
import type { GameRenderer } from '../render/gameRenderer';
import type { RenderApp } from '../render/renderApp';
import type { World } from '../sim/world';
import type { Shell } from '../ui/shell';

export interface DebugContext {
  readonly world: World;
  readonly game: GameRenderer;
  readonly render: RenderApp;
  readonly input: InputManager;
  readonly loop: FixedStepLoop;
  readonly raf: RafDriver;
  readonly stats: FrameStats;
  readonly frames: readonly InputFrame[];
  readonly tier: QualityTier;
  readonly device: DeviceInfo;
  readonly shell: Shell;
  readonly audio: AudioEngine;
  readonly loadoutButton: LoadoutButton;
  /** Starts a mode as the menu does. */
  readonly music: MusicPlayer;
  readonly startMode: (mode: 'training' | 'gauntlet' | 'battleground') => void;
}
