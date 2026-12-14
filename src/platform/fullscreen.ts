/**
 * Fullscreen and landscape lock (SPEC §10.3, §12.1). Both are optional: hosts and browsers may
 * refuse them (iPhone Safari has no element fullscreen), and the game must run fine without.
 */

export function fullscreenAvailable(): boolean {
  return (
    document.fullscreenEnabled && typeof document.documentElement.requestFullscreen === 'function'
  );
}

export function isFullscreen(): boolean {
  return document.fullscreenElement !== null;
}

/** Enters or leaves fullscreen; must be called from a user gesture. Resolves when done or refused. */
export async function toggleFullscreen(): Promise<void> {
  try {
    if (isFullscreen()) {
      await document.exitFullscreen();
      return;
    }
    await document.documentElement.requestFullscreen({ navigationUI: 'hide' });
    await lockLandscape();
  } catch {
    // Refused by the browser or the host frame: keep playing in the page.
  }
}

/** Older Safari has no screen.orientation, and only some browsers implement lock(). */
interface MaybeLockableScreen {
  readonly orientation?: { readonly lock?: (orientation: 'landscape') => Promise<void> };
}

/** Locks landscape where the browser allows it (Android Chrome in fullscreen). */
export async function lockLandscape(): Promise<void> {
  try {
    await (screen as MaybeLockableScreen).orientation?.lock?.('landscape');
  } catch {
    // Not supported or not allowed outside fullscreen.
  }
}
