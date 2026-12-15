/// <reference types="vite/client" />

/** Version from package.json, injected at build time. */
declare const __APP_VERSION__: string;
/** Short git commit id of the build, or "nogit". */
declare const __BUILD_SHA__: string;
/** True in dev, debug and preview builds: debug overlay and test hooks are kept. Stripped otherwise. */
declare const __DEBUG__: boolean;
/** True for hosts with a strict Content Security Policy: PixiJS runs without eval. */
declare const __CSP_SAFE__: boolean;

/** Side-effect import with no typings for its "import" condition: installs eval-free PixiJS paths. */
declare module 'pixi.js/unsafe-eval';

interface Window {
  /**
   * Android back button (MainActivity calls it): closes the open panel or opens the menu and
   * returns true; false lets the app go to the background.
   */
  __runebladeBack?: () => boolean;
}
