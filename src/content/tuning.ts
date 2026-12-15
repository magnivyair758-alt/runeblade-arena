/**
 * Default tuning values (SPEC Appendix A). Every gameplay number lives in src/content with a type;
 * systems read them from here and never hard-code them (SPEC §14.2 invariant 4).
 *
 * Units: world units (1 unit = 1 px at the 1920x1080 reference view), seconds and milliseconds.
 */

export interface FighterTuning {
  /** Collision radius in units. */
  readonly radius: number;
  /** Top move speed in units/s. */
  readonly moveSpeed: number;
  /** Acceleration toward the stick direction in units/s². */
  readonly acceleration: number;
  /** Deceleration when there is no move input, in units/s². */
  readonly friction: number;
  readonly baseHp: number;
}

export interface InputTuning {
  /** Floating touch joystick radius in CSS px (SPEC §10.3). */
  readonly touchJoystickRadiusPx: number;
  /** Fraction of the radius ignored around the joystick centre. */
  readonly touchDeadZone: number;
  /** Share of the screen width, from the left edge, where a touch starts the joystick. */
  readonly touchJoystickZone: number;
  /** Seconds the released joystick takes to fade out. */
  readonly touchFadeS: number;
  /** Radial dead zone of gamepad sticks. */
  readonly stickDeadZone: number;
  /** Right-stick magnitude that counts as aiming. */
  readonly aimStickThreshold: number;
  /** Trigger travel that counts as pressed. */
  readonly triggerThreshold: number;
  /** Mouse travel in CSS px that marks the mouse as the active device. */
  readonly mouseWakePx: number;
}

export interface DummyTuning {
  readonly radius: number;
  readonly hp: number;
  readonly poise: number;
  /** Seconds without hits before health and poise refill. */
  readonly resetS: number;
  /** Speed at which a knocked-away dummy drifts back to its post, units/s. */
  readonly homeSpeed: number;
  /** Share of knockback a dummy takes (it is planted in the ground). */
  readonly knockbackScale: number;
}

export interface Tuning {
  readonly worldScale: number;
  readonly simHz: number;
  readonly fighter: FighterTuning;
  readonly iceFrictionScale: number;
  readonly dash: {
    readonly distance: number;
    readonly durationS: number;
    readonly invulnerableS: number;
    readonly cooldownS: number;
    /** How fast the stick turns a dash in flight, per second (0 = straight line). */
    readonly steerPerS: number;
  };
  readonly inputBufferMs: number;
  readonly knockback: { readonly light: number; readonly heavy: number; readonly decay: number };
  readonly poise: {
    readonly max: number;
    readonly regenDelayS: number;
    /** Seconds a broken-poise target stays staggered. */
    readonly staggerS: number;
  };
  readonly hitStopMs: {
    readonly light: number;
    readonly heavy: number;
    readonly kill: number;
    readonly reaction: number;
  };
  readonly shakeTrauma: {
    readonly light: number;
    readonly heavy: number;
    readonly explosion: number;
    readonly bossSlam: number;
  };
  readonly projectileSpeed: {
    readonly min: number;
    readonly max: number;
    readonly fireball: number;
  };
  readonly ultimate: {
    readonly max: number;
    readonly perDamageDealt: number;
    readonly perDamageTaken: number;
    /** Meter gained per second in Training, so the ultimate can be tried at once. */
    readonly trainingFillPerS: number;
  };
  readonly training: {
    /** Seconds before used-up oil and burnt grass come back. */
    readonly propRegrowS: number;
  };
  readonly cast: {
    /** Share of move speed kept while casting. */
    readonly moveScale: number;
  };
  /** Runeblade Guard: block from the front; the first moment is a parry. */
  readonly guard: {
    readonly moveScale: number;
    readonly parryS: number;
    /** Share of damage that gets through a block. */
    readonly blockScale: number;
    /** Half-angle covered in front, degrees. */
    readonly coverDeg: number;
    /** How long a parried attacker reels. */
    readonly parryStaggerS: number;
  };
  /** Fighters struck by a light hit reel this long, so combos connect (SPEC §4.4 feel). */
  readonly flinchS: number;
  /** Knocked into a wall at speed: a wall-bang. */
  readonly wall: {
    readonly minSpeed: number;
    readonly damage: number;
    readonly stunS: number;
    /** Share of the speed kept on the bounce. */
    readonly bounce: number;
  };
  readonly aimAssist: {
    readonly gamepadConeDeg: number;
    readonly touchSmartConeDeg: number;
    /** Farthest target the assists consider, world units. */
    readonly rangeUnits: number;
  };
  readonly dummy: DummyTuning;
  readonly camera: {
    /** Share of the distance toward the aim point the camera leads by. */
    readonly lookAhead: number;
    /** Angular frequency of the critically damped follow, in rad/s. */
    readonly followOmega: number;
    /** World units the look-ahead reaches at most. */
    readonly lookAheadMax: number;
    /** Share of the way the camera leans toward a living boss. */
    readonly bossPull: number;
    /** Slow motion on the last kill of a round or room: real seconds and time scale. */
    readonly slowMoS: number;
    readonly slowMoScale: number;
  };
  readonly coopRevive: { readonly holdS: number; readonly dropOutS: number };
  readonly versusRound: { readonly durationS: number };
  readonly net: { readonly snapshotHz: number; readonly interpolationMs: number };
  readonly input: InputTuning;
}

export const TUNING: Tuning = {
  worldScale: 1,
  simHz: 60,
  fighter: { radius: 22, moveSpeed: 260, acceleration: 2400, friction: 2000, baseHp: 100 },
  iceFrictionScale: 0.25,
  // Owner's request (D-034): a longer, slower dash that can be steered.
  dash: { distance: 300, durationS: 0.34, invulnerableS: 0.2, cooldownS: 1, steerPerS: 9 },
  inputBufferMs: 120,
  knockback: { light: 140, heavy: 420, decay: 1800 },
  poise: { max: 30, regenDelayS: 1.5, staggerS: 0.45 },
  hitStopMs: { light: 50, heavy: 90, kill: 140, reaction: 110 },
  shakeTrauma: { light: 0.15, heavy: 0.35, explosion: 0.5, bossSlam: 0.7 },
  projectileSpeed: { min: 650, max: 900, fireball: 700 },
  ultimate: { max: 100, perDamageDealt: 1 / 10, perDamageTaken: 1 / 12, trainingFillPerS: 25 },
  training: { propRegrowS: 8 },
  cast: { moveScale: 0.35 },
  guard: { moveScale: 0.35, parryS: 0.18, blockScale: 0, coverDeg: 80, parryStaggerS: 0.9 },
  /** A hit fighter cannot attack for this long (D-034). */
  flinchS: 0.5,
  wall: { minSpeed: 520, damage: 6, stunS: 0.35, bounce: 0.35 },
  aimAssist: { gamepadConeDeg: 12, touchSmartConeDeg: 70, rangeUnits: 460 },
  dummy: { radius: 28, hp: 400, poise: 30, resetS: 2, homeSpeed: 90, knockbackScale: 0.6 },
  camera: {
    lookAhead: 0.12,
    followOmega: 9,
    lookAheadMax: 160,
    bossPull: 0.33,
    slowMoS: 0.6,
    slowMoScale: 0.25,
  },
  coopRevive: { holdS: 2, dropOutS: 15 },
  versusRound: { durationS: 90 },
  net: { snapshotHz: 30, interpolationMs: 100 },
  input: {
    touchJoystickRadiusPx: 64,
    touchDeadZone: 0.15,
    touchJoystickZone: 0.5,
    touchFadeS: 0.25,
    stickDeadZone: 0.15,
    aimStickThreshold: 0.3,
    triggerThreshold: 0.35,
    mouseWakePx: 4,
  },
};

/** Seconds per simulation tick. */
export const TICK_S = 1 / TUNING.simHz;
/** Milliseconds per simulation tick. */
export const TICK_MS = 1000 / TUNING.simHz;

/** Whole simulation ticks in a duration given in seconds (rounded to the nearest tick). */
export function secondsToTicks(seconds: number): number {
  return Math.round(seconds * TUNING.simHz);
}

/** Whole simulation ticks in a duration given in milliseconds. */
export function msToTicks(ms: number): number {
  return Math.round((ms * TUNING.simHz) / 1000);
}
