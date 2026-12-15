/**
 * Haptics (SPEC §9.4): navigator.vibrate where it exists (Android browsers and the Android app;
 * iOS has none and is skipped silently), and gamepad dual-rumble. Patterns in milliseconds.
 */

export const HAPTIC = {
  hitTaken: [30],
  heavyHitDealt: [15],
  shatter: [20, 40, 20],
  explosion: [25],
  reaction: [12, 30, 18],
  parry: [10, 25, 35],
  wallHit: [40],
  bossSlam: [60, 40, 30],
  defeat: [80, 60, 120],
} as const;

export class Haptics {
  enabled = true;
  /** 0..1 strength; vibration has no amplitude in browsers, so low strength shortens pulses. */
  strength = 1;

  vibrate(pattern: readonly number[]): void {
    if (!this.enabled || this.strength <= 0 || typeof navigator.vibrate !== 'function') return;
    try {
      navigator.vibrate(
        pattern.map((ms, i) => (i % 2 === 0 ? Math.max(1, Math.round(ms * this.strength)) : ms)),
      );
    } catch {
      // Refused (no user activation yet, or blocked by the host).
    }
  }
}
