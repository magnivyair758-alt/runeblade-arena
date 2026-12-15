/**
 * Arena sounds: guard and parry, wall impacts, enemy voices, the boss, room and round cues.
 * Same offline layering as recipes.ts (transient, body, tail); all synthesized, nothing sampled.
 */

import type { Rng } from '../core/rng';
import { click, ring, thump, vary, whoosh, type Recipe } from './recipes';
import { chain, drive, envelope, filter, noise, osc, type Ctx } from './synth';

export type ArenaSoundId =
  | 'parry'
  | 'block'
  | 'wallHit'
  | 'enemyWindup'
  | 'enemyStrike'
  | 'enemyDeath'
  | 'spawnPortal'
  | 'fuse'
  | 'bossSlam'
  | 'bossRoar'
  | 'meteor'
  | 'roomClear'
  | 'boonPick'
  | 'roundStart'
  | 'victory'
  | 'defeat'
  | 'hurt';

/** Filtered noise with an envelope: rumble, grit, hiss. */
function band(
  ctx: Ctx,
  rng: Rng,
  at: number,
  type: BiquadFilterType,
  hz: number,
  q: number,
  attack: number,
  peak: number,
  release: number,
): void {
  const src = noise(ctx, attack + release + 0.05, rng);
  chain(src, filter(ctx, type, hz, q), envelope(ctx, at, attack, peak, release), ctx.destination);
  src.start(at);
}

/** A tone gliding from one pitch to another. */
function glide(
  ctx: Ctx,
  type: OscillatorType,
  at: number,
  from: number,
  to: number,
  attack: number,
  peak: number,
  release: number,
  lowpass = 4000,
): void {
  const o = osc(ctx, type, from);
  o.frequency.setValueAtTime(from, at);
  o.frequency.exponentialRampToValueAtTime(to, at + attack + release);
  chain(
    o,
    filter(ctx, 'lowpass', lowpass),
    envelope(ctx, at, attack, peak, release),
    ctx.destination,
  );
  o.start(at);
  o.stop(at + attack + release + 0.05);
}

/** A rising run of bell notes over a scale of ratios. */
function arpeggio(
  ctx: Ctx,
  rng: Rng,
  root: number,
  steps: readonly number[],
  gap: number,
  peak: number,
): void {
  for (let k = 0; k < steps.length; k++) {
    ring(ctx, k * gap, root * steps[k] * vary(rng, 0.005), 2.0, 0.9, 0.9, peak);
  }
}

const sfx = (
  id: ArenaSoundId,
  seconds: number,
  variants: number,
  gainDb: number,
  priority: number,
  build: (ctx: Ctx, rng: Rng) => void,
): Recipe => ({
  id,
  seconds,
  variants,
  bus: 'sfx',
  gainDb,
  priority,
  build,
});

export const ARENA_RECIPES: readonly Recipe[] = [
  // A bright steel ring: the most satisfying sound in the game.
  sfx('parry', 1.1, 2, 0, 6, (ctx, rng) => {
    click(ctx, rng, 0, 5000, 1, 0.004);
    ring(ctx, 0, 1480 * vary(rng, 0.02), 2.76, 3, 0.9, 0.5);
    ring(ctx, 0.005, 2210 * vary(rng, 0.02), 1.41, 1.2, 0.7, 0.3);
    whoosh(ctx, rng, 2500, 7000, 0.12, 0.4);
  }),
  // Dull wood-and-metal clank.
  sfx('block', 0.45, 3, -3, 4, (ctx, rng) => {
    click(ctx, rng, 0, 1800, 0.8, 0.006);
    thump(ctx, 0, 180 * vary(rng, 0.08), 90, 0.12, 0.7);
    ring(ctx, 0.002, 640 * vary(rng, 0.05), 1.73, 1.5, 0.22, 0.2);
  }),
  // Body into stone: thud, crack, falling grit.
  sfx('wallHit', 0.9, 3, 0, 5, (ctx, rng) => {
    thump(ctx, 0, 85 * vary(rng, 0.08), 38, 0.28, 1);
    click(ctx, rng, 0, 900, 0.9, 0.015);
    band(ctx, rng, 0.01, 'lowpass', 1400, 0.7, 0.004, 0.6, 0.25);
    for (let k = 0; k < 7; k++) click(ctx, rng, 0.1 + rng.float() * 0.6, 2800, 0.1, 0.005);
  }),
  // A low inhale that rises: "something is coming".
  sfx('enemyWindup', 0.6, 3, -8, 2, (ctx, rng) => {
    glide(ctx, 'sawtooth', 0, 70 * vary(rng, 0.1), 140, 0.4, 0.35, 0.15, 700);
    band(ctx, rng, 0, 'bandpass', 600, 2, 0.4, 0.3, 0.15);
  }),
  sfx('enemyStrike', 0.4, 3, -5, 3, (ctx, rng) => {
    whoosh(ctx, rng, 600, 2200, 0.16, 0.8);
    thump(ctx, 0.05, 110, 60, 0.12, 0.4);
  }),
  // Ember puff: a crackle that scatters upward.
  sfx('enemyDeath', 0.8, 3, -3, 4, (ctx, rng) => {
    thump(ctx, 0, 140, 50, 0.2, 0.6);
    band(ctx, rng, 0, 'highpass', 2500, 0.7, 0.01, 0.35, 0.4);
    for (let k = 0; k < 9; k++) click(ctx, rng, rng.float() * 0.5, 3500, 0.2, 0.004);
    glide(ctx, 'sine', 0.02, 500, 1300, 0.02, 0.15, 0.35);
  }),
  // A swelling hum: a portal opening.
  sfx('spawnPortal', 1.1, 2, -10, 1, (ctx, rng) => {
    glide(ctx, 'triangle', 0, 120, 260, 0.8, 0.4, 0.25, 1500);
    band(ctx, rng, 0, 'bandpass', 900, 3, 0.8, 0.25, 0.25);
  }),
  // Hissing fuse with a quickening tick.
  sfx('fuse', 0.6, 2, -6, 3, (ctx, rng) => {
    band(ctx, rng, 0, 'highpass', 4000, 0.7, 0.02, 0.5, 0.5);
    for (let k = 0; k < 5; k++) click(ctx, rng, k * 0.1, 2000, 0.4, 0.004);
  }),
  // The ground breaking under a giant fist.
  sfx('bossSlam', 1.6, 2, 2, 7, (ctx, rng) => {
    thump(ctx, 0, 55, 24, 0.7, 1);
    click(ctx, rng, 0, 400, 1, 0.03);
    const grit = noise(ctx, 1, rng);
    chain(
      grit,
      drive(ctx, 4),
      filter(ctx, 'lowpass', 700),
      envelope(ctx, 0, 0.01, 0.8, 0.9),
      ctx.destination,
    );
    grit.start(0);
    for (let k = 0; k < 10; k++) click(ctx, rng, 0.2 + rng.float(), 2200, 0.12, 0.006);
  }),
  // A furnace roar: layered growl with rising pitch and wind.
  sfx('bossRoar', 2.2, 1, 1, 7, (ctx, rng) => {
    glide(ctx, 'sawtooth', 0, 48, 85, 0.5, 0.6, 1.5, 500);
    glide(ctx, 'square', 0.05, 72, 110, 0.5, 0.25, 1.4, 380);
    band(ctx, rng, 0, 'bandpass', 380, 0.8, 0.4, 0.7, 1.6);
    whoosh(ctx, rng, 300, 1400, 1.6, 0.4);
  }),
  // Falling whistle then the impact.
  sfx('meteor', 1.4, 2, -2, 5, (ctx, rng) => {
    glide(ctx, 'sine', 0, 1600 * vary(rng, 0.05), 380, 0.05, 0.18, 0.55);
    thump(ctx, 0.62, 70, 30, 0.5, 0.9);
    band(ctx, rng, 0.62, 'lowpass', 1200, 0.7, 0.005, 0.7, 0.6);
  }),
  sfx('hurt', 0.35, 3, -4, 4, (ctx, rng) => {
    thump(ctx, 0, 120 * vary(rng, 0.06), 55, 0.18, 0.9);
    band(ctx, rng, 0, 'lowpass', 900, 0.7, 0.003, 0.5, 0.15);
  }),
  // Cues: bell runs over a hum (pentatonic-ish ratios; no borrowed melodies).
  {
    ...sfx('roomClear', 2.2, 1, -2, 8, (ctx, rng) => {
      arpeggio(ctx, rng, 392, [1, 1.125, 1.5, 2], 0.11, 0.3);
      glide(ctx, 'triangle', 0, 196, 196, 0.05, 0.12, 1.8, 900);
    }),
    bus: 'ui',
  },
  {
    ...sfx('boonPick', 1.4, 2, -3, 8, (ctx, rng) => {
      arpeggio(ctx, rng, 660, [1, 1.5, 2.25], 0.07, 0.25);
      band(ctx, rng, 0, 'highpass', 6000, 0.7, 0.05, 0.2, 0.6);
    }),
    bus: 'ui',
  },
  {
    ...sfx('roundStart', 2, 1, -1, 8, (ctx, rng) => {
      ring(ctx, 0, 110, 1.41, 4, 1.8, 0.6);
      ring(ctx, 0, 220 * vary(rng, 0.003), 2.4, 1.5, 1.4, 0.25);
      thump(ctx, 0, 90, 40, 0.4, 0.7);
    }),
    bus: 'ui',
  },
  {
    ...sfx('victory', 2.8, 1, -1, 9, (ctx, rng) => {
      arpeggio(ctx, rng, 262, [1, 1.25, 1.5, 2, 2.5, 3], 0.12, 0.28);
      glide(ctx, 'triangle', 0.6, 131, 131, 0.2, 0.18, 2, 800);
    }),
    bus: 'ui',
  },
  {
    ...sfx('defeat', 2.4, 1, -2, 9, (ctx, rng) => {
      arpeggio(ctx, rng, 330, [1.5, 1.2, 1, 0.75], 0.2, 0.25);
      glide(ctx, 'sawtooth', 0, 110, 70, 0.3, 0.15, 1.8, 400);
    }),
    bus: 'ui',
  },
];
