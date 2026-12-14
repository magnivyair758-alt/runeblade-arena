/**
 * Camera: critically damped follow with look-ahead toward the aim (SPEC §8.1), clamped so the view
 * never leaves the arena (plus its wall band). Presentation only: it never touches the simulation.
 */

export interface CameraBounds {
  readonly minX: number;
  readonly minY: number;
  readonly maxX: number;
  readonly maxY: number;
}

/**
 * One axis of a critically damped spring: moves `current` toward `target` without overshoot.
 * Returns the new value and stores the new velocity in state.v.
 */
export function smoothDamp(
  current: number,
  target: number,
  state: { v: number },
  omega: number,
  dt: number,
): number {
  const x = omega * dt;
  const decay = 1 / (1 + x + 0.48 * x * x + 0.235 * x * x * x);
  const change = current - target;
  const temp = (state.v + omega * change) * dt;
  state.v = (state.v - omega * temp) * decay;
  return target + (change + temp) * decay;
}

function clampAxis(value: number, min: number, max: number): number {
  // Arena smaller than the view on this axis: centre it.
  if (min > max) return (min + max) / 2;
  return value < min ? min : value > max ? max : value;
}

export class Camera {
  /** Centre of the view in world units. */
  x = 0;
  y = 0;
  private readonly vx = { v: 0 };
  private readonly vy = { v: 0 };
  private bounds: CameraBounds = { minX: 0, minY: 0, maxX: 0, maxY: 0 };

  /**
   * Limits the view centre so a viewW x viewH view stays inside the rectangle
   * (left, top)-(right, bottom).
   */
  setLimits(
    left: number,
    top: number,
    right: number,
    bottom: number,
    viewW: number,
    viewH: number,
  ): void {
    this.bounds = {
      minX: left + viewW / 2,
      maxX: right - viewW / 2,
      minY: top + viewH / 2,
      maxY: bottom - viewH / 2,
    };
  }

  /** Jumps straight to a point (spawn, round start). */
  snap(x: number, y: number): void {
    this.x = clampAxis(x, this.bounds.minX, this.bounds.maxX);
    this.y = clampAxis(y, this.bounds.minY, this.bounds.maxY);
    this.vx.v = 0;
    this.vy.v = 0;
  }

  /** Follows a target point; omega is the spring's angular frequency (higher = snappier). */
  follow(targetX: number, targetY: number, omega: number, dt: number): void {
    const tx = clampAxis(targetX, this.bounds.minX, this.bounds.maxX);
    const ty = clampAxis(targetY, this.bounds.minY, this.bounds.maxY);
    this.x = smoothDamp(this.x, tx, this.vx, omega, dt);
    this.y = smoothDamp(this.y, ty, this.vy, omega, dt);
  }
}
