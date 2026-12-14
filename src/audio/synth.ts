/**
 * Synthesis building blocks for offline-rendered sound recipes (SPEC §9.1): noise, oscillators,
 * filters, envelopes and soft clipping on an OfflineAudioContext.
 */

import type { Rng } from '../core/rng';

export type Ctx = OfflineAudioContext;

/** A buffer of white noise, seeded so every variant is reproducible. */
export function noise(ctx: Ctx, seconds: number, rng: Rng): AudioBufferSourceNode {
  const length = Math.max(1, Math.ceil(seconds * ctx.sampleRate));
  const buffer = ctx.createBuffer(1, length, ctx.sampleRate);
  const data = buffer.getChannelData(0);
  for (let i = 0; i < length; i++) data[i] = rng.float() * 2 - 1;
  const src = ctx.createBufferSource();
  src.buffer = buffer;
  return src;
}

export function osc(ctx: Ctx, type: OscillatorType, frequency: number): OscillatorNode {
  const o = ctx.createOscillator();
  o.type = type;
  o.frequency.value = frequency;
  return o;
}

export function filter(
  ctx: Ctx,
  type: BiquadFilterType,
  frequency: number,
  q = 0.707,
): BiquadFilterNode {
  const f = ctx.createBiquadFilter();
  f.type = type;
  f.frequency.value = frequency;
  f.Q.value = q;
  return f;
}

/** A gain node shaped as attack-then-exponential-decay, starting at `at` seconds. */
export function envelope(
  ctx: Ctx,
  at: number,
  attack: number,
  peak: number,
  decay: number,
): GainNode {
  const g = ctx.createGain();
  g.gain.setValueAtTime(0.0001, at);
  g.gain.linearRampToValueAtTime(peak, at + attack);
  g.gain.exponentialRampToValueAtTime(0.0001, at + attack + decay);
  return g;
}

/** Soft clipper for grit (tanh curve). */
export function drive(ctx: Ctx, amount: number): WaveShaperNode {
  const shaper = ctx.createWaveShaper();
  const curve = new Float32Array(1024);
  for (let i = 0; i < curve.length; i++) {
    const x = (i / (curve.length - 1)) * 2 - 1;
    curve[i] = Math.tanh(x * amount) / Math.tanh(amount);
  }
  shaper.curve = curve;
  return shaper;
}

/** Connects nodes in a chain and returns the last one. */
export function chain(...nodes: AudioNode[]): AudioNode {
  for (let i = 0; i < nodes.length - 1; i++) nodes[i].connect(nodes[i + 1]);
  return nodes[nodes.length - 1];
}

/** Scales a rendered buffer so its peak sits at -3 dBFS (SPEC §9.1 mix target). */
export function normalize(buffer: AudioBuffer): AudioBuffer {
  const target = Math.pow(10, -3 / 20);
  let peak = 0;
  for (let c = 0; c < buffer.numberOfChannels; c++) {
    const data = buffer.getChannelData(c);
    for (const v of data) peak = Math.max(peak, Math.abs(v));
  }
  if (peak <= 0) return buffer;
  const k = target / peak;
  for (let c = 0; c < buffer.numberOfChannels; c++) {
    const data = buffer.getChannelData(c);
    for (let i = 0; i < data.length; i++) data[i] *= k;
  }
  return buffer;
}
