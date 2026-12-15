/**
 * Music themes (SPEC §9.3): a mode, a tempo, a chord progression and stems written by small
 * pattern rules. Each stem renders into its own seamless loop: one bar extra is rendered and
 * its tail folded back onto the start, so pads and reverb ring across the loop point.
 */

import { Rng } from '../../core/rng';
import { bass, bell, hat, kick, pad, pluck, reverb, snare, warDrum, type MusicCtx } from './voices';

export type StemId = 'pad' | 'bass' | 'perc' | 'arp' | 'boss' | 'bells';
export type ThemeId = 'emberForge' | 'menu';

export interface ThemeDef {
  readonly id: ThemeId;
  readonly bpm: number;
  /** MIDI note of the tonic. */
  readonly root: number;
  /** Semitones of the seven scale degrees. */
  readonly mode: readonly number[];
  /** Scale degree of each bar's chord (0 = tonic). */
  readonly progression: readonly number[];
  readonly stems: readonly StemId[];
}

const PHRYGIAN = [0, 1, 3, 5, 7, 8, 10];
const AEOLIAN = [0, 2, 3, 5, 7, 8, 10];

export const THEMES: Readonly<Record<ThemeId, ThemeDef>> = {
  // Ember Forge in D Phrygian: the flat second gives the forge its menace.
  emberForge: {
    id: 'emberForge',
    bpm: 116,
    root: 50,
    mode: PHRYGIAN,
    progression: [0, 0, 1, 0, 6, 5, 1, 4],
    stems: ['pad', 'bass', 'perc', 'arp', 'boss'],
  },
  menu: {
    id: 'menu',
    bpm: 76,
    root: 57,
    mode: AEOLIAN,
    progression: [0, 5, 2, 6, 0, 3, 5, 4],
    stems: ['pad', 'bells', 'arp'],
  },
};

export const MUSIC_RATE = 24000;

/** Target loudness (RMS) of each rendered stem. */
const STEM_RMS: Readonly<Record<StemId, number>> = {
  pad: 0.09,
  bass: 0.11,
  perc: 0.1,
  arp: 0.06,
  boss: 0.1,
  bells: 0.06,
};

/** Seconds per beat and per bar (4/4). */
export function timing(def: ThemeDef): { beat: number; bar: number; loop: number } {
  const beat = 60 / def.bpm;
  return { beat, bar: beat * 4, loop: beat * 4 * def.progression.length };
}

/** MIDI note of scale degree `degree` (may exceed 6: next octave). */
function degreeNote(def: ThemeDef, degree: number): number {
  const octave = Math.floor(degree / 7);
  return def.root + def.mode[((degree % 7) + 7) % 7] + octave * 12;
}

function triad(def: ThemeDef, degree: number, octave: number): number[] {
  return [0, 2, 4].map((k) => degreeNote(def, degree + k) + octave * 12);
}

function write(ctx: MusicCtx, out: AudioNode, def: ThemeDef, stem: StemId, rng: Rng): void {
  const { beat, bar } = timing(def);
  const eighth = beat / 2;
  const sixteenth = beat / 4;
  def.progression.forEach((degree, b) => {
    const t0 = b * bar;
    const last = b === def.progression.length - 1;
    switch (stem) {
      case 'pad':
        pad(ctx, out, triad(def, degree, 0), t0, bar, 0.06);
        break;
      case 'bass': {
        const pattern = [1, 0, 1, 1, 0, 1, 1, 0];
        pattern.forEach((on, k) => {
          if (!on) return;
          const note = degreeNote(def, degree + (k === 6 && last ? 4 : 0)) - 24;
          bass(ctx, out, note, t0 + k * eighth, eighth * 0.9, 0.5);
        });
        break;
      }
      case 'perc':
        for (const k of [0, 2, 2.75]) kick(ctx, out, t0 + k * beat, 0.9);
        for (const k of [1, 3]) snare(ctx, out, t0 + k * beat, 0.45, rng);
        for (let k = 0; k < 8; k++)
          hat(ctx, out, t0 + k * eighth, k % 2 ? 0.12 : 0.2, k === 7, rng);
        if (last)
          for (let k = 0; k < 4; k++)
            snare(ctx, out, t0 + 3 * beat + k * sixteenth, 0.2 + k * 0.08, rng);
        break;
      case 'arp': {
        const notes = triad(def, degree, 1);
        const order = [0, 1, 2, 1, 0, 2, 1, 2];
        const step = def.id === 'menu' ? eighth : sixteenth;
        const count = Math.round(bar / step);
        for (let k = 0; k < count; k++) {
          const note = notes[order[k % order.length]] + (k % 8 >= 4 ? 12 : 0);
          pluck(ctx, out, note, t0 + k * step, 0.6, def.id === 'menu' ? 0.18 : 0.22, rng);
        }
        break;
      }
      case 'boss':
        // War drums on a driving syncopation and a low growl ostinato.
        for (const k of [0, 0.75, 1.5, 2, 2.5, 3.25, 3.5])
          warDrum(ctx, out, t0 + k * beat, k % 1 ? 70 : 55, 0.8, rng);
        for (let k = 0; k < 16; k++) {
          if (k % 4 === 3) continue;
          bass(
            ctx,
            out,
            degreeNote(def, degree) - 12 + (k % 8 === 6 ? 1 : 0),
            t0 + k * sixteenth,
            sixteenth * 0.8,
            0.35,
          );
        }
        break;
      case 'bells': {
        // Sparse melody: chord tones on a few beats, chosen by the seeded generator.
        const tones = triad(def, degree, 1);
        for (let k = 0; k < 4; k++) {
          if (!rng.chance(k === 0 ? 0.9 : 0.4)) continue;
          bell(
            ctx,
            out,
            tones[rng.int(3)] + 12,
            t0 + k * beat + (rng.chance(0.3) ? eighth : 0),
            2.4,
            0.16,
          );
        }
        break;
      }
    }
  });
}

/** Renders one stem as a seamless mono loop. */
export async function renderStem(def: ThemeDef, stem: StemId): Promise<AudioBuffer> {
  const { bar, loop } = timing(def);
  const loopLength = Math.round(loop * MUSIC_RATE);
  const ctx = new OfflineAudioContext(1, loopLength + Math.round(bar * MUSIC_RATE), MUSIC_RATE);
  const rng = new Rng((def.id.length * 131 + stem.length * 977) ^ 0x6d75);
  const master = ctx.createGain();
  master.connect(ctx.destination);
  const wet = stem === 'perc' || stem === 'boss' ? 0.12 : 0.35;
  const input = reverb(ctx, master, 2.2, wet, rng);
  write(ctx, input, def, stem, rng);
  const rendered = await ctx.startRendering();
  // Fold the tail past the loop end back onto the start.
  const loopBuffer = new AudioBuffer({
    length: loopLength,
    numberOfChannels: 1,
    sampleRate: MUSIC_RATE,
  });
  const src = rendered.getChannelData(0);
  const dst = loopBuffer.getChannelData(0);
  dst.set(src.subarray(0, loopLength));
  for (let i = loopLength; i < src.length; i++) dst[i - loopLength] += src[i];
  // Level each stem to a loudness of its own (RMS), never past a peak of 0.9, so the mix
  // balance lives in STEM_RMS and the player's levels rather than in how dense a pattern is.
  let sum = 0;
  let peak = 0;
  for (const v of dst) {
    sum += v * v;
    peak = Math.max(peak, Math.abs(v));
  }
  const rms = Math.sqrt(sum / dst.length);
  if (rms > 0) {
    const k = Math.min(STEM_RMS[stem] / rms, 0.9 / peak);
    for (let i = 0; i < dst.length; i++) dst[i] *= k;
  }
  return loopBuffer;
}
