/**
 * Sound recipes (SPEC §9.2, Appendix B). Each builds a layered graph (transient, body, tail) into
 * an OfflineAudioContext; variants differ through the seeded generator. Rendered once at load.
 */

import type { Rng } from '../core/rng';
import { chain, drive, envelope, filter, noise, osc, type Ctx } from './synth';
import type { ArenaSoundId } from './arenaRecipes';
import type { SpellSoundId } from './spellRecipes';

export type SoundId =
  | 'swing'
  | 'swingHeavy'
  | 'hit'
  | 'hitHeavy'
  | 'dash'
  | 'footstep'
  | 'uiClick'
  | 'break'
  | SpellSoundId
  | ArenaSoundId;
export type BusId = 'sfx' | 'ui' | 'ambience' | 'music';

export interface Recipe {
  readonly id: SoundId;
  readonly seconds: number;
  readonly variants: number;
  readonly bus: BusId;
  /** Level relative to the bus, in dB (impacts sit 3 dB above swings, SPEC §9.1). */
  readonly gainDb: number;
  /** Higher keeps its voice when the voice limit forces a steal. */
  readonly priority: number;
  readonly build: (ctx: Ctx, rng: Rng) => void;
}

export const vary = (rng: Rng, amount: number): number => 1 + (rng.float() * 2 - 1) * amount;

/** Band-passed noise sweeping up: the air a blade cuts. */
export function whoosh(
  ctx: Ctx,
  rng: Rng,
  from: number,
  to: number,
  seconds: number,
  peak: number,
): void {
  const src = noise(ctx, seconds + 0.05, rng);
  const bp = filter(ctx, 'bandpass', from * vary(rng, 0.1), 1.3);
  bp.frequency.exponentialRampToValueAtTime(to * vary(rng, 0.1), seconds * 0.8);
  chain(src, bp, envelope(ctx, 0, seconds * 0.25, peak, seconds * 0.75), ctx.destination);
  src.start(0);
  const air = noise(ctx, seconds + 0.2, rng);
  chain(
    air,
    filter(ctx, 'highpass', 6000),
    envelope(ctx, seconds * 0.3, 0.02, peak * 0.18, 0.2),
    ctx.destination,
  );
  air.start(0);
}

/** A sine that drops in pitch: the body of an impact. */
export function thump(
  ctx: Ctx,
  at: number,
  from: number,
  to: number,
  seconds: number,
  peak: number,
): void {
  const o = osc(ctx, 'sine', from);
  o.frequency.setValueAtTime(from, at);
  o.frequency.exponentialRampToValueAtTime(to, at + seconds);
  chain(o, envelope(ctx, at, 0.004, peak, seconds), ctx.destination);
  o.start(at);
  o.stop(at + seconds + 0.05);
}

export function click(
  ctx: Ctx,
  rng: Rng,
  at: number,
  hp: number,
  peak: number,
  seconds = 0.008,
): void {
  const src = noise(ctx, seconds + 0.01, rng);
  chain(
    src,
    filter(ctx, 'highpass', hp),
    envelope(ctx, at, 0.0008, peak, seconds),
    ctx.destination,
  );
  src.start(at);
}

/** FM bell or metal ring: carrier modulated at a non-integer ratio. */
export function ring(
  ctx: Ctx,
  at: number,
  carrier: number,
  ratio: number,
  index: number,
  seconds: number,
  peak: number,
): void {
  const c = osc(ctx, 'sine', carrier);
  const m = osc(ctx, 'sine', carrier * ratio);
  const depth = ctx.createGain();
  depth.gain.setValueAtTime(carrier * index, at);
  depth.gain.exponentialRampToValueAtTime(carrier * 0.05, at + seconds);
  m.connect(depth).connect(c.frequency);
  chain(c, envelope(ctx, at, 0.002, peak, seconds), ctx.destination);
  m.start(at);
  c.start(at);
  m.stop(at + seconds + 0.05);
  c.stop(at + seconds + 0.05);
}

export const RECIPES: readonly Recipe[] = [
  {
    id: 'swing',
    seconds: 0.32,
    variants: 4,
    bus: 'sfx',
    gainDb: -5,
    priority: 1,
    build: (ctx, rng) => {
      whoosh(ctx, rng, 1900, 5200, 0.13, 0.9);
    },
  },
  {
    id: 'swingHeavy',
    seconds: 0.45,
    variants: 3,
    bus: 'sfx',
    gainDb: -4,
    priority: 2,
    build: (ctx, rng) => {
      whoosh(ctx, rng, 900, 3400, 0.22, 0.9);
      thump(ctx, 0.02, 120, 70, 0.2, 0.35);
    },
  },
  {
    id: 'hit',
    seconds: 0.4,
    variants: 4,
    bus: 'sfx',
    gainDb: -2,
    priority: 3,
    build: (ctx, rng) => {
      click(ctx, rng, 0, 3200, 0.9);
      thump(ctx, 0, 95 * vary(rng, 0.08), 52, 0.15, 0.9);
      const crunch = noise(ctx, 0.15, rng);
      chain(
        crunch,
        filter(ctx, 'bandpass', 1300 * vary(rng, 0.2), 0.9),
        envelope(ctx, 0.002, 0.004, 0.7, 0.1),
        ctx.destination,
      );
      crunch.start(0);
      ring(ctx, 0.01, 2300 * vary(rng, 0.05), 1.41, 0.6, 0.25, 0.08);
    },
  },
  {
    id: 'hitHeavy',
    seconds: 0.9,
    variants: 3,
    bus: 'sfx',
    gainDb: 0,
    priority: 4,
    build: (ctx, rng) => {
      click(ctx, rng, 0, 1200, 0.9, 0.012);
      thump(ctx, 0, 62 * vary(rng, 0.06), 34, 0.32, 1);
      const grit = noise(ctx, 0.35, rng);
      chain(
        grit,
        drive(ctx, 3),
        filter(ctx, 'lowpass', 1100),
        envelope(ctx, 0.003, 0.006, 0.55, 0.3),
        ctx.destination,
      );
      grit.start(0);
      ring(ctx, 0.01, 420 * vary(rng, 0.06), 1.41, 2.2, 0.6, 0.18);
      for (let k = 0; k < 5; k++) click(ctx, rng, 0.18 + rng.float() * 0.45, 2500, 0.12, 0.006);
    },
  },
  {
    id: 'dash',
    seconds: 0.4,
    variants: 3,
    bus: 'sfx',
    gainDb: -6,
    priority: 2,
    build: (ctx, rng) => {
      const src = noise(ctx, 0.3, rng);
      const bp = filter(ctx, 'bandpass', 500, 1.1);
      bp.frequency.exponentialRampToValueAtTime(2600 * vary(rng, 0.1), 0.1);
      bp.frequency.exponentialRampToValueAtTime(800, 0.25);
      chain(src, bp, envelope(ctx, 0, 0.05, 0.9, 0.2), ctx.destination);
      src.start(0);
      thump(ctx, 0, 150, 80, 0.08, 0.3);
    },
  },
  {
    id: 'footstep',
    seconds: 0.12,
    variants: 5,
    bus: 'sfx',
    gainDb: -20,
    priority: 0,
    build: (ctx, rng) => {
      const src = noise(ctx, 0.06, rng);
      chain(
        src,
        filter(ctx, 'bandpass', 900 * vary(rng, 0.25), 2),
        envelope(ctx, 0, 0.002, 0.8, 0.04),
        ctx.destination,
      );
      src.start(0);
      thump(ctx, 0, 130 * vary(rng, 0.1), 80, 0.03, 0.5);
    },
  },
  {
    id: 'uiClick',
    seconds: 0.06,
    variants: 2,
    bus: 'ui',
    gainDb: -9,
    priority: 5,
    build: (ctx, rng) => {
      click(ctx, rng, 0, 4000, 0.6, 0.002);
      const o = osc(ctx, 'sine', 1200 * vary(rng, 0.03));
      chain(o, envelope(ctx, 0, 0.001, 0.6, 0.03), ctx.destination);
      o.start(0);
      o.stop(0.05);
    },
  },
  {
    id: 'break',
    seconds: 1.3,
    variants: 2,
    bus: 'sfx',
    gainDb: -1,
    priority: 5,
    build: (ctx, rng) => {
      thump(ctx, 0, 70, 30, 0.35, 0.8);
      // A rising shimmer of bells as the target dissolves into light.
      for (let k = 0; k < 6; k++) {
        ring(ctx, 0.04 + k * 0.07, 880 * Math.pow(1.26, k) * vary(rng, 0.02), 2.01, 0.8, 0.7, 0.16);
      }
    },
  },
];
