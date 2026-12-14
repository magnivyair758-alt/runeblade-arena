/**
 * Deterministic math for the simulation.
 *
 * Math.sin, Math.cos and Math.atan2 may return different last bits on different JavaScript engines,
 * which would make the same inputs produce different states on a phone and a PC. These functions use
 * only +, -, *, / and Math.sqrt, which IEEE 754 requires to be correctly rounded everywhere.
 *
 * Angles in the simulation are uint16 "angle units": a full turn is 65536, 0 points along +x and
 * 16384 (a quarter turn) points along +y, which is down on screen.
 */

export const ANGLE_FULL = 65536;
export const ANGLE_HALF = 32768;
export const ANGLE_QUARTER = 16384;

const PI = 3.141592653589793;
const HALF_PI = 1.5707963267948966;
const RADIANS_PER_UNIT = HALF_PI / ANGLE_QUARTER;
const UNITS_PER_RADIAN = ANGLE_QUARTER / HALF_PI;

/** sin(x) for x in [0, π/2] by its Taylor series through x^15 (error below 1e-11). */
function sinQuarter(x: number): number {
  const x2 = x * x;
  return (
    x *
    (1 +
      x2 *
        (-1 / 6 +
          x2 *
            (1 / 120 +
              x2 *
                (-1 / 5040 +
                  x2 *
                    (1 / 362880 +
                      x2 * (-1 / 39916800 + x2 * (1 / 6227020800 + x2 * (-1 / 1307674368000))))))))
  );
}

/** Quarter-wave sine table built once from the polynomial, so every engine gets identical values. */
const SIN_TABLE = new Float64Array(ANGLE_QUARTER + 1);
for (let i = 0; i <= ANGLE_QUARTER; i++) {
  SIN_TABLE[i] = i === ANGLE_QUARTER ? 1 : sinQuarter(i * RADIANS_PER_UNIT);
}

/** Wraps any integer angle into 0..65535. */
export function wrapAngle(angle: number): number {
  return angle & 0xffff;
}

/** Sine of an angle in angle units. */
export function sin16(angle: number): number {
  const a = angle & 0xffff;
  const r = a & (ANGLE_QUARTER - 1);
  switch (a >> 14) {
    case 0:
      return SIN_TABLE[r];
    case 1:
      return SIN_TABLE[ANGLE_QUARTER - r];
    case 2:
      return -SIN_TABLE[r];
    default:
      return -SIN_TABLE[ANGLE_QUARTER - r];
  }
}

/** Cosine of an angle in angle units. */
export function cos16(angle: number): number {
  return sin16(angle + ANGLE_QUARTER);
}

/** atan(t) for t in [0, 1]: two argument halvings, then a Taylor series (error below 1e-11). */
function atanUnit(t: number): number {
  const t1 = t / (1 + Math.sqrt(1 + t * t));
  const u = t1 / (1 + Math.sqrt(1 + t1 * t1));
  const u2 = u * u;
  const series =
    u *
    (1 +
      u2 * (-1 / 3 + u2 * (1 / 5 + u2 * (-1 / 7 + u2 * (1 / 9 + u2 * (-1 / 11 + u2 * (1 / 13)))))));
  return 4 * series;
}

/** Angle in radians of the vector (x, y), in (-π, π]. */
export function atan2Det(y: number, x: number): number {
  if (x === 0 && y === 0) return 0;
  const ax = Math.abs(x);
  const ay = Math.abs(y);
  const steep = ay > ax;
  let r = atanUnit(steep ? ax / ay : ay / ax);
  if (steep) r = HALF_PI - r;
  if (x < 0) r = PI - r;
  return y < 0 ? -r : r;
}

/** Angle of the vector (x, y) in angle units, 0..65535. */
export function atan2Angle(y: number, x: number): number {
  return Math.round(atan2Det(y, x) * UNITS_PER_RADIAN) & 0xffff;
}

/** Signed shortest difference b - a between two angles, in -32768..32767 angle units. */
export function angleDelta(a: number, b: number): number {
  return (((b - a) & 0xffff) << 16) >> 16;
}

/** Converts degrees to angle units (not wrapped). */
export function degreesToAngle(degrees: number): number {
  return Math.round((degrees * ANGLE_FULL) / 360);
}

/** Converts angle units to radians, for presentation code. */
export function angleToRadians(angle: number): number {
  return (angle & 0xffff) * RADIANS_PER_UNIT;
}

export function clamp(value: number, min: number, max: number): number {
  return value < min ? min : value > max ? max : value;
}

export function lerp(a: number, b: number, t: number): number {
  return a + (b - a) * t;
}

/** Length of the vector (x, y). */
export function length2(x: number, y: number): number {
  return Math.sqrt(x * x + y * y);
}
