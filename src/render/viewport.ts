/**
 * Fits the fixed 1920x1080 gameplay view into any screen (SPEC §7.1). The view is scaled uniformly
 * and centred; extra width or height shows decorative border, never extra tactical space, so every
 * player in a PvP match sees exactly the same area.
 */

export interface ViewportFit {
  /** Screen size in CSS px. */
  screenW: number;
  screenH: number;
  /** CSS px per world unit. */
  scale: number;
  /** The gameplay view rectangle on screen, in CSS px. */
  viewX: number;
  viewY: number;
  viewW: number;
  viewH: number;
}

export function createViewportFit(): ViewportFit {
  return { screenW: 0, screenH: 0, scale: 1, viewX: 0, viewY: 0, viewW: 0, viewH: 0 };
}

/** Computes the fit of a viewW x viewH view into a screenW x screenH screen. */
export function fitView(
  screenW: number,
  screenH: number,
  viewW: number,
  viewH: number,
  out: ViewportFit,
): ViewportFit {
  const w = Math.max(1, screenW);
  const h = Math.max(1, screenH);
  const scale = Math.min(w / viewW, h / viewH);
  out.screenW = w;
  out.screenH = h;
  out.scale = scale;
  out.viewW = viewW * scale;
  out.viewH = viewH * scale;
  out.viewX = (w - out.viewW) / 2;
  out.viewY = (h - out.viewH) / 2;
  return out;
}
