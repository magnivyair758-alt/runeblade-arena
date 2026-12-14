/**
 * Entry point of the dev-only tools, loaded dynamically by main.ts in debug builds.
 */

import type { DebugContext } from './context';
import { DebugOverlay } from './overlay';
import { installTestHooks } from './testHooks';

export function installDebugTools(ctx: DebugContext): void {
  new DebugOverlay(ctx);
  installTestHooks(ctx);
}
