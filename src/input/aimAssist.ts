/**
 * Aim assistance (SPEC §10.2, §10.3): smart auto-aim for touch taps (nearest target within a
 * 70-degree cone) and the gamepad aim-assist cone (12 degrees). Pure: works on plain arrays.
 */

export interface AimTargets {
  /** The aiming fighter, world units. */
  x: number;
  y: number;
  count: number;
  readonly xs: Float64Array;
  readonly ys: Float64Array;
}

export function createAimTargets(capacity: number): AimTargets {
  return { x: 0, y: 0, count: 0, xs: new Float64Array(capacity), ys: new Float64Array(capacity) };
}

/**
 * The angle (radians) toward the nearest target within `range` whose direction lies inside the
 * cone of total width `coneRad` around `reference`, or NaN when there is none.
 */
export function assistedAim(
  t: AimTargets,
  reference: number,
  coneRad: number,
  range: number,
): number {
  let best = Number.NaN;
  let bestDistance = range;
  const half = coneRad / 2;
  for (let k = 0; k < t.count; k++) {
    const dx = t.xs[k] - t.x;
    const dy = t.ys[k] - t.y;
    const distance = Math.hypot(dx, dy);
    if (distance > bestDistance) continue;
    const angle = Math.atan2(dy, dx);
    const off = Math.abs(Math.atan2(Math.sin(angle - reference), Math.cos(angle - reference)));
    if (off > half) continue;
    best = angle;
    bestDistance = distance;
  }
  return best;
}
