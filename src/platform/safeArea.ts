/**
 * Safe-area insets (notches, rounded corners, home indicators) in CSS px, read from
 * env(safe-area-inset-*) through a hidden probe element. Zero where the browser reports none.
 */

export interface Insets {
  top: number;
  right: number;
  bottom: number;
  left: number;
}

let probe: HTMLDivElement | null = null;

export function readSafeArea(out: Insets): Insets {
  if (!probe) {
    probe = document.createElement('div');
    probe.style.cssText =
      'position:fixed;visibility:hidden;pointer-events:none;inset:0;' +
      'padding:env(safe-area-inset-top,0px) env(safe-area-inset-right,0px) ' +
      'env(safe-area-inset-bottom,0px) env(safe-area-inset-left,0px)';
    document.body.appendChild(probe);
  }
  const style = getComputedStyle(probe);
  out.top = parseFloat(style.paddingTop) || 0;
  out.right = parseFloat(style.paddingRight) || 0;
  out.bottom = parseFloat(style.paddingBottom) || 0;
  out.left = parseFloat(style.paddingLeft) || 0;
  return out;
}
