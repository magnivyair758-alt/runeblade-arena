/**
 * Music voices (SPEC §9.3), rendered into an OfflineAudioContext: detuned saw pads with a slow
 * filter, a plucky bass, noise percussion, Karplus-Strong plucks, FM bells, low war drums, and a
 * convolution reverb whose impulse is generated here.
 */

import type { Rng } from '../../core/rng';

export type MusicCtx = OfflineAudioContext;

export const midiHz = (note: number): number => 440 * Math.pow(2, (note - 69) / 12);

function gainAt(
  ctx: MusicCtx,
  at: number,
  attack: number,
  peak: number,
  hold: number,
  release: number,
): GainNode {
  const g = ctx.createGain();
  g.gain.setValueAtTime(0, at);
  g.gain.linearRampToValueAtTime(peak, at + attack);
  g.gain.setValueAtTime(peak, at + attack + hold);
  g.gain.linearRampToValueAtTime(0, at + attack + hold + release);
  return g;
}

function noiseBuffer(ctx: MusicCtx, seconds: number, rng: Rng): AudioBuffer {
  const length = Math.max(1, Math.ceil(seconds * ctx.sampleRate));
  const buffer = ctx.createBuffer(1, length, ctx.sampleRate);
  const data = buffer.getChannelData(0);
  for (let i = 0; i < length; i++) data[i] = rng.float() * 2 - 1;
  return buffer;
}

/** A sustained chord: three detuned saws per note through a low-pass that breathes. */
export function pad(
  ctx: MusicCtx,
  out: AudioNode,
  notes: readonly number[],
  at: number,
  seconds: number,
  level: number,
): void {
  const filter = ctx.createBiquadFilter();
  filter.type = 'lowpass';
  filter.Q.value = 0.8;
  filter.frequency.setValueAtTime(500, at);
  filter.frequency.linearRampToValueAtTime(1300, at + seconds * 0.5);
  filter.frequency.linearRampToValueAtTime(600, at + seconds);
  const env = gainAt(ctx, at, seconds * 0.25, level, seconds * 0.5, seconds * 0.35);
  filter.connect(env).connect(out);
  for (const note of notes) {
    for (const cents of [-9, 0, 8]) {
      const o = ctx.createOscillator();
      o.type = 'sawtooth';
      o.frequency.value = midiHz(note);
      o.detune.value = cents;
      o.connect(filter);
      o.start(at);
      o.stop(at + seconds * 1.15);
    }
  }
}

/** A short plucked bass note: square and sub sine through a closing filter. */
export function bass(
  ctx: MusicCtx,
  out: AudioNode,
  note: number,
  at: number,
  seconds: number,
  level: number,
): void {
  const filter = ctx.createBiquadFilter();
  filter.type = 'lowpass';
  filter.Q.value = 4;
  filter.frequency.setValueAtTime(900, at);
  filter.frequency.exponentialRampToValueAtTime(140, at + seconds);
  const env = gainAt(ctx, at, 0.005, level, seconds * 0.4, seconds * 0.55);
  filter.connect(env).connect(out);
  for (const [type, mult, gain] of [
    ['square', 1, 0.5],
    ['sine', 0.5, 1],
  ] as const) {
    const o = ctx.createOscillator();
    o.type = type;
    o.frequency.value = midiHz(note) * mult;
    const g = ctx.createGain();
    g.gain.value = gain;
    o.connect(g).connect(filter);
    o.start(at);
    o.stop(at + seconds + 0.05);
  }
}

export function kick(ctx: MusicCtx, out: AudioNode, at: number, level: number): void {
  const o = ctx.createOscillator();
  o.frequency.setValueAtTime(130, at);
  o.frequency.exponentialRampToValueAtTime(42, at + 0.18);
  const env = gainAt(ctx, at, 0.002, level, 0.04, 0.22);
  o.connect(env).connect(out);
  o.start(at);
  o.stop(at + 0.3);
}

export function snare(ctx: MusicCtx, out: AudioNode, at: number, level: number, rng: Rng): void {
  const src = ctx.createBufferSource();
  src.buffer = noiseBuffer(ctx, 0.25, rng);
  const bp = ctx.createBiquadFilter();
  bp.type = 'bandpass';
  bp.frequency.value = 1900;
  bp.Q.value = 0.7;
  src
    .connect(bp)
    .connect(gainAt(ctx, at, 0.002, level, 0.02, 0.16))
    .connect(out);
  src.start(at);
  const body = ctx.createOscillator();
  body.frequency.setValueAtTime(220, at);
  body.frequency.exponentialRampToValueAtTime(150, at + 0.08);
  body.connect(gainAt(ctx, at, 0.002, level * 0.5, 0.01, 0.08)).connect(out);
  body.start(at);
  body.stop(at + 0.12);
}

export function hat(
  ctx: MusicCtx,
  out: AudioNode,
  at: number,
  level: number,
  open: boolean,
  rng: Rng,
): void {
  const src = ctx.createBufferSource();
  src.buffer = noiseBuffer(ctx, open ? 0.3 : 0.06, rng);
  const hp = ctx.createBiquadFilter();
  hp.type = 'highpass';
  hp.frequency.value = 7000;
  src
    .connect(hp)
    .connect(gainAt(ctx, at, 0.001, level, 0.005, open ? 0.25 : 0.04))
    .connect(out);
  src.start(at);
}

/** A low drum: sine with a pitch drop and a skin of filtered noise. */
export function warDrum(
  ctx: MusicCtx,
  out: AudioNode,
  at: number,
  pitch: number,
  level: number,
  rng: Rng,
): void {
  const o = ctx.createOscillator();
  o.frequency.setValueAtTime(pitch * 1.6, at);
  o.frequency.exponentialRampToValueAtTime(pitch, at + 0.12);
  o.connect(gainAt(ctx, at, 0.003, level, 0.05, 0.45)).connect(out);
  o.start(at);
  o.stop(at + 0.6);
  const src = ctx.createBufferSource();
  src.buffer = noiseBuffer(ctx, 0.2, rng);
  const lp = ctx.createBiquadFilter();
  lp.type = 'lowpass';
  lp.frequency.value = 600;
  src
    .connect(lp)
    .connect(gainAt(ctx, at, 0.002, level * 0.4, 0.01, 0.15))
    .connect(out);
  src.start(at);
}

/** Karplus-Strong pluck computed into a buffer (a feedback delay in Web Audio cannot go short enough). */
export function pluck(
  ctx: MusicCtx,
  out: AudioNode,
  note: number,
  at: number,
  seconds: number,
  level: number,
  rng: Rng,
): void {
  const rate = ctx.sampleRate;
  const period = Math.max(2, Math.round(rate / midiHz(note)));
  const length = Math.ceil(seconds * rate);
  const buffer = ctx.createBuffer(1, length, rate);
  const data = buffer.getChannelData(0);
  const ring = new Float32Array(period);
  for (let i = 0; i < period; i++) ring[i] = rng.float() * 2 - 1;
  let prev = 0;
  for (let i = 0; i < length; i++) {
    const k = i % period;
    const v = ring[k];
    ring[k] = 0.996 * 0.5 * (v + prev);
    prev = v;
    data[i] = v * level;
  }
  const src = ctx.createBufferSource();
  src.buffer = buffer;
  const lp = ctx.createBiquadFilter();
  lp.type = 'lowpass';
  lp.frequency.value = 3200;
  src.connect(lp).connect(out);
  src.start(at);
}

/** FM bell: carrier at a non-integer ratio to its modulator, decaying index. */
export function bell(
  ctx: MusicCtx,
  out: AudioNode,
  note: number,
  at: number,
  seconds: number,
  level: number,
): void {
  const f = midiHz(note);
  const c = ctx.createOscillator();
  c.frequency.value = f;
  const m = ctx.createOscillator();
  m.frequency.value = f * 3.5;
  const depth = ctx.createGain();
  depth.gain.setValueAtTime(f * 2.2, at);
  depth.gain.exponentialRampToValueAtTime(f * 0.05, at + seconds);
  m.connect(depth).connect(c.frequency);
  const env = ctx.createGain();
  env.gain.setValueAtTime(0, at);
  env.gain.linearRampToValueAtTime(level, at + 0.004);
  env.gain.exponentialRampToValueAtTime(0.0001, at + seconds);
  c.connect(env).connect(out);
  c.start(at);
  m.start(at);
  c.stop(at + seconds + 0.05);
  m.stop(at + seconds + 0.05);
}

/** A convolution reverb on an impulse of decaying noise. Returns its input. */
export function reverb(
  ctx: MusicCtx,
  out: AudioNode,
  seconds: number,
  wet: number,
  rng: Rng,
): AudioNode {
  const length = Math.ceil(seconds * ctx.sampleRate);
  const impulse = ctx.createBuffer(1, length, ctx.sampleRate);
  const data = impulse.getChannelData(0);
  for (let i = 0; i < length; i++) data[i] = (rng.float() * 2 - 1) * Math.pow(1 - i / length, 3);
  const conv = ctx.createConvolver();
  conv.buffer = impulse;
  const input = ctx.createGain();
  const dry = ctx.createGain();
  const wetGain = ctx.createGain();
  wetGain.gain.value = wet;
  input.connect(dry).connect(out);
  input.connect(conv).connect(wetGain).connect(out);
  return input;
}
