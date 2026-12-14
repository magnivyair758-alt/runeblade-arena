/**
 * Device detection. Controls and UI adapt to the active input device at runtime (input/); these
 * flags only pick sensible starting defaults.
 */

export interface DeviceInfo {
  /** The primary pointer is a finger. */
  readonly touchPrimary: boolean;
  /** Small touch screen: starts at Medium quality with a 60 fps cap. */
  readonly isPhone: boolean;
  readonly isIOS: boolean;
  readonly isAndroid: boolean;
}

export function detectDevice(): DeviceInfo {
  const coarse = window.matchMedia('(pointer: coarse)').matches;
  const touchPoints = navigator.maxTouchPoints;
  const ua = navigator.userAgent;
  // iPadOS reports a desktop Mac user agent, but a Mac has no touch points.
  const isIOS = /iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && touchPoints > 1);
  const isAndroid = /Android/.test(ua);
  const touchPrimary = coarse || ((isIOS || isAndroid) && touchPoints > 0);
  const shortSide = Math.min(window.screen.width, window.screen.height);
  return {
    touchPrimary,
    isPhone: touchPrimary && shortSide < 600,
    isIOS,
    isAndroid,
  };
}
