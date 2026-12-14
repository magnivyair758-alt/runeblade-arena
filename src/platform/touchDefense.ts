/**
 * Browser defenses for touch play (SPEC §10.3): no pull-to-refresh, double-tap zoom, pinch zoom,
 * long-press menus or text selection while the game has the screen. CSS (touch-action: none,
 * overscroll-behavior: none, user-select: none) does most of the work; these listeners cover the
 * browsers that ignore it.
 */

const prevent = (e: Event): void => {
  e.preventDefault();
};

export function installTouchDefenses(gameRoot: HTMLElement): () => void {
  const passiveFalse = { passive: false } as const;
  const preventTouchMove = (e: TouchEvent): void => {
    if (e.cancelable) e.preventDefault();
  };
  gameRoot.addEventListener('touchmove', preventTouchMove, passiveFalse);
  document.addEventListener('contextmenu', prevent);
  document.addEventListener('selectstart', prevent);
  document.addEventListener('dblclick', prevent);
  // iOS Safari pinch gestures.
  document.addEventListener('gesturestart', prevent, passiveFalse);
  document.addEventListener('gesturechange', prevent, passiveFalse);

  return () => {
    gameRoot.removeEventListener('touchmove', preventTouchMove);
    document.removeEventListener('contextmenu', prevent);
    document.removeEventListener('selectstart', prevent);
    document.removeEventListener('dblclick', prevent);
    document.removeEventListener('gesturestart', prevent);
    document.removeEventListener('gesturechange', prevent);
  };
}
