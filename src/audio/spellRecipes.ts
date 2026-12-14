/**
 * Spell, weapon-bolt and reaction sounds (SPEC Appendix B). Same layering as recipes.ts:
 * transient, body, tail, rendered offline into variants.
 */

import type { Rng } from '../core/rng';
import { click, ring, thump, vary, whoosh, type Recipe } from './recipes';
import { chain, drive, envelope, filter, noise, osc, type Ctx } from './synth';

export type SpellSoundId =
  | 'staffBolt'
  | 'boltHit'
  | 'fireCast'
  | 'fireImpact'
  | 'iceShards'
  | 'iceHit'
  | 'shatter'
  | 'chainLightning'
  | 'blink'
  | 'tidalWave'
  | 'splash'
  | 'frostNova'
  | 'manaBurst'
  | 'tempest'
  | 'steamHiss'
  | 'spark'
  | 'sizzle'
  | 'sting';

/** Random crackle: short filtered impulses spread over `seconds`. */
function crackle(
  ctx: Ctx,
  rng: Rng,
  at: number,
  seconds: number,
  count: number,
  peak: number,
): void {
  for (let k = 0; k < count; k++)
    click(
      ctx,
      rng,
      at + rng.float() * seconds,
      1800 + rng.float() * 3000,
      peak * (0.4 + rng.float() * 0.6),
      0.004,
    );
}

/** A resonant glassy ping. */
function ping(ctx: Ctx, at: number, freq: number, seconds: number, peak: number): void {
  const o = osc(ctx, 'sine', freq);
  chain(o, envelope(ctx, at, 0.001, peak, seconds), ctx.destination);
  o.start(at);
  o.stop(at + seconds + 0.05);
}

function swell(
  ctx: Ctx,
  rng: Rng,
  at: number,
  seconds: number,
  from: number,
  to: number,
  peak: number,
): void {
  const src = noise(ctx, seconds + 0.1, rng);
  const lp = filter(ctx, 'lowpass', from, 0.9);
  lp.frequency.setValueAtTime(from, at);
  lp.frequency.exponentialRampToValueAtTime(to, at + seconds * 0.6);
  const g = ctx.createGain();
  g.gain.setValueAtTime(0.0001, at);
  g.gain.linearRampToValueAtTime(peak, at + seconds * 0.45);
  g.gain.exponentialRampToValueAtTime(0.0001, at + seconds);
  chain(src, lp, g, ctx.destination);
  src.start(at);
}

function sfx(
  id: SpellSoundId,
  seconds: number,
  variants: number,
  gainDb: number,
  priority: number,
  build: Recipe['build'],
): Recipe {
  return { id, seconds, variants, bus: 'sfx', gainDb, priority, build };
}

export const SPELL_RECIPES: readonly Recipe[] = [
  sfx('staffBolt', 0.18, 4, -8, 1, (ctx, rng) => {
    const o = osc(ctx, 'triangle', 700 * vary(rng, 0.05));
    o.frequency.exponentialRampToValueAtTime(1500, 0.08);
    chain(o, envelope(ctx, 0, 0.003, 0.7, 0.12), ctx.destination);
    o.start(0);
    o.stop(0.17);
    whoosh(ctx, rng, 2500, 6000, 0.08, 0.3);
  }),
  sfx('boltHit', 0.25, 3, -7, 2, (ctx, rng) => {
    click(ctx, rng, 0, 2500, 0.7);
    ring(ctx, 0, 1700 * vary(rng, 0.06), 1.5, 0.8, 0.18, 0.35);
  }),
  sfx('fireCast', 0.6, 3, -5, 2, (ctx, rng) => {
    click(ctx, rng, 0, 600, 0.6, 0.02);
    swell(ctx, rng, 0, 0.45, 300, 3000, 0.8);
    crackle(ctx, rng, 0.1, 0.45, 10, 0.25);
  }),
  sfx('fireImpact', 1.0, 3, 0, 4, (ctx, rng) => {
    click(ctx, rng, 0, 900, 1, 0.012);
    const burst = noise(ctx, 0.5, rng);
    chain(
      burst,
      drive(ctx, 2.5),
      filter(ctx, 'lowpass', 2200),
      envelope(ctx, 0, 0.004, 0.9, 0.4),
      ctx.destination,
    );
    burst.start(0);
    thump(ctx, 0, 72 * vary(rng, 0.08), 38, 0.35, 1);
    crackle(ctx, rng, 0.08, 0.7, 18, 0.25);
  }),
  sfx('iceShards', 0.5, 3, -5, 2, (ctx, rng) => {
    click(ctx, rng, 0, 5000, 0.5, 0.003);
    for (let k = 0; k < 3; k++)
      ping(ctx, 0.01 + k * 0.035, (2000 + k * 800) * vary(rng, 0.05), 0.22, 0.35);
    whoosh(ctx, rng, 4000, 8000, 0.1, 0.25);
  }),
  sfx('iceHit', 0.3, 4, -6, 2, (ctx, rng) => {
    click(ctx, rng, 0, 4000, 0.8, 0.004);
    ping(ctx, 0, 3200 * vary(rng, 0.1), 0.15, 0.35);
    thump(ctx, 0, 120, 70, 0.06, 0.4);
  }),
  sfx('shatter', 1.1, 2, 0, 5, (ctx, rng) => {
    click(ctx, rng, 0, 3000, 1, 0.01);
    thump(ctx, 0, 90, 45, 0.18, 0.7);
    for (let k = 0; k < 22; k++)
      ping(ctx, rng.float() * 0.5, 2200 + rng.float() * 4200, 0.12 + rng.float() * 0.3, 0.12);
    const hiss = noise(ctx, 0.4, rng);
    chain(hiss, filter(ctx, 'highpass', 5000), envelope(ctx, 0, 0.002, 0.4, 0.3), ctx.destination);
    hiss.start(0);
  }),
  sfx('chainLightning', 0.7, 3, -3, 3, (ctx, rng) => {
    click(ctx, rng, 0, 4000, 1, 0.006);
    const buzz = osc(ctx, 'sawtooth', 110 * vary(rng, 0.1));
    const crush = ctx.createWaveShaper();
    const curve = new Float32Array(256);
    for (let k = 0; k < curve.length; k++) curve[k] = Math.round(((k / 255) * 2 - 1) * 4) / 4;
    crush.curve = curve;
    const gate = ctx.createGain();
    gate.gain.setValueAtTime(0, 0);
    for (let t = 0; t < 0.25; t += 0.02) gate.gain.setValueAtTime(rng.chance(0.7) ? 0.5 : 0, t);
    gate.gain.setValueAtTime(0, 0.26);
    chain(buzz, crush, filter(ctx, 'highpass', 400), gate, ctx.destination);
    buzz.start(0);
    buzz.stop(0.3);
    thump(ctx, 0.12, 60, 32, 0.5, 0.35);
  }),
  sfx('blink', 0.4, 3, -6, 2, (ctx, rng) => {
    const o = osc(ctx, 'sine', 300);
    o.frequency.exponentialRampToValueAtTime(2400 * vary(rng, 0.05), 0.18);
    const g = ctx.createGain();
    g.gain.setValueAtTime(0.0001, 0);
    g.gain.exponentialRampToValueAtTime(0.7, 0.17);
    g.gain.exponentialRampToValueAtTime(0.0001, 0.21);
    chain(o, g, ctx.destination);
    o.start(0);
    o.stop(0.25);
    click(ctx, rng, 0.2, 3000, 0.6, 0.01);
  }),
  sfx('tidalWave', 1.0, 2, -2, 3, (ctx, rng) => {
    swell(ctx, rng, 0, 0.8, 200, 1400, 1);
    for (let k = 0; k < 10; k++) {
      const at = 0.3 + rng.float() * 0.6;
      const b = osc(ctx, 'sine', 400 + rng.float() * 900);
      b.frequency.exponentialRampToValueAtTime(1400 + rng.float() * 900, at + 0.04);
      chain(b, envelope(ctx, at, 0.002, 0.12, 0.05), ctx.destination);
      b.start(at);
      b.stop(at + 0.08);
    }
  }),
  sfx('splash', 0.4, 3, -5, 2, (ctx, rng) => {
    const s = noise(ctx, 0.3, rng);
    chain(
      s,
      filter(ctx, 'bandpass', 1500 * vary(rng, 0.2), 0.7),
      envelope(ctx, 0, 0.005, 0.8, 0.25),
      ctx.destination,
    );
    s.start(0);
    thump(ctx, 0, 140, 80, 0.08, 0.4);
  }),
  sfx('frostNova', 0.9, 2, -3, 3, (ctx, rng) => {
    whoosh(ctx, rng, 800, 5000, 0.3, 0.8);
    ring(ctx, 0.02, 1320 * vary(rng, 0.03), 2.01, 0.5, 0.7, 0.25);
    for (let k = 0; k < 8; k++)
      ping(ctx, 0.05 + rng.float() * 0.4, 3000 + rng.float() * 3000, 0.2, 0.08);
  }),
  sfx('manaBurst', 0.7, 2, -3, 3, (ctx, rng) => {
    thump(ctx, 0, 110, 50, 0.25, 0.8);
    for (const f of [440, 554, 659]) ping(ctx, 0.01, f * vary(rng, 0.01), 0.5, 0.18);
    whoosh(ctx, rng, 600, 3000, 0.25, 0.5);
  }),
  sfx('tempest', 1.4, 2, -4, 4, (ctx, rng) => {
    const n = noise(ctx, 1.3, rng);
    const bp = filter(ctx, 'bandpass', 2400, 3);
    const am = ctx.createGain();
    am.gain.setValueAtTime(0, 0);
    for (let t = 0; t < 1.3; t += 0.06)
      am.gain.linearRampToValueAtTime(t % 0.12 < 0.06 ? 0.7 : 0.15, t);
    am.gain.linearRampToValueAtTime(0, 1.3);
    chain(n, bp, am, ctx.destination);
    n.start(0);
    ring(ctx, 0, 880, 1.41, 1.5, 0.9, 0.2);
  }),
  sfx('steamHiss', 1.0, 2, -5, 3, (ctx, rng) => {
    const s = noise(ctx, 0.9, rng);
    chain(s, filter(ctx, 'highpass', 3000), envelope(ctx, 0, 0.03, 0.8, 0.8), ctx.destination);
    s.start(0);
  }),
  sfx('spark', 0.5, 3, -4, 3, (ctx, rng) => {
    click(ctx, rng, 0, 5000, 0.9, 0.004);
    crackle(ctx, rng, 0.01, 0.35, 14, 0.4);
  }),
  sfx('sizzle', 0.25, 4, -16, 0, (ctx, rng) => {
    crackle(ctx, rng, 0, 0.18, 5, 0.4);
  }),
  // A two-note bell motif; each reaction plays it at its own pitch over its own layer.
  sfx('sting', 0.9, 2, -2, 6, (ctx, rng) => {
    ring(ctx, 0, 660 * vary(rng, 0.005), 2.0, 1.2, 0.5, 0.35);
    ring(ctx, 0.09, 990 * vary(rng, 0.005), 2.0, 1.2, 0.7, 0.4);
  }),
];
