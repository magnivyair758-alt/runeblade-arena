/**
 * Audio engine (SPEC §9.1): one AudioContext, resumed on the first user gesture and suspended while
 * the page is hidden; SFX, UI, Ambience and Music buses into a master limiter; every recipe
 * rendered offline into variants during loading; variation, voice limits and stereo position.
 */

import { Rng } from '../core/rng';
import { normalize } from './synth';
import { RECIPES, type BusId, type Recipe, type SoundId } from './recipes';
import { ARENA_RECIPES } from './arenaRecipes';
import { SPELL_RECIPES } from './spellRecipes';

const ALL_RECIPES: readonly Recipe[] = [...RECIPES, ...SPELL_RECIPES, ...ARENA_RECIPES];

const SAMPLE_RATE = 44100;
const MAX_VOICES = 32;
const MAX_PER_SOUND = 4;

interface Voice {
  readonly id: SoundId;
  readonly source: AudioBufferSourceNode;
  readonly priority: number;
  readonly started: number;
}

export interface PlayOptions {
  /** Stereo position, -1 left to 1 right. */
  pan?: number;
  /** Extra level in dB. */
  gainDb?: number;
  /** Playback-rate multiplier (pitch). */
  rate?: number;
}

const dbToGain = (db: number): number => Math.pow(10, db / 20);

export class AudioEngine {
  private ctx: AudioContext | null = null;
  private buses: Record<BusId, GainNode> | null = null;
  private readonly busVolume: Record<BusId, number> = { sfx: 1, ui: 1, ambience: 1, music: 1 };
  private readonly buffers = new Map<SoundId, AudioBuffer[]>();
  private readonly recipes = new Map<SoundId, Recipe>();
  private readonly lastVariant = new Map<SoundId, number>();
  private readonly voices: Voice[] = [];
  private readonly rng = new Rng(0xa0d10);
  private muted = false;

  constructor() {
    for (const r of ALL_RECIPES) this.recipes.set(r.id, r);
  }

  /** True once sounds are rendered and a gesture has started the context. */
  get ready(): boolean {
    return this.ctx !== null && this.ctx.state === 'running' && this.buffers.size > 0;
  }

  /**
   * Renders every recipe's variants with OfflineAudioContext, a few per frame so loading never
   * stalls. Works before any user gesture: offline contexts make no sound.
   */
  async renderAll(): Promise<void> {
    if (typeof OfflineAudioContext === 'undefined') return;
    for (const recipe of ALL_RECIPES) {
      const variants: AudioBuffer[] = [];
      for (let v = 0; v < recipe.variants; v++) {
        const ctx = new OfflineAudioContext(
          1,
          Math.ceil(recipe.seconds * SAMPLE_RATE),
          SAMPLE_RATE,
        );
        recipe.build(ctx, new Rng((recipe.id.length * 7919 + v * 104729) ^ 0x5eed));
        variants.push(normalize(await ctx.startRendering()));
      }
      this.buffers.set(recipe.id, variants);
      await new Promise((resolve) => setTimeout(resolve, 0));
    }
  }

  /** The running context, once a gesture has created it (for the music player). */
  get context(): AudioContext | null {
    return this.ctx;
  }

  bus(id: BusId): GainNode | null {
    return this.buses ? this.buses[id] : null;
  }

  /** Creates or resumes the context; call from user gestures (mobile browsers require one). */
  unlock(): void {
    if (typeof AudioContext === 'undefined') return;
    if (!this.ctx) {
      try {
        this.ctx = new AudioContext({ latencyHint: 'interactive' });
      } catch {
        return;
      }
      const master = this.ctx.createDynamicsCompressor();
      master.threshold.value = -3;
      master.knee.value = 0;
      master.ratio.value = 20;
      master.attack.value = 0.002;
      master.release.value = 0.1;
      master.connect(this.ctx.destination);
      const make = (id: BusId): GainNode => {
        const g = (this.ctx as AudioContext).createGain();
        g.gain.value = this.busVolume[id];
        g.connect(master);
        return g;
      };
      this.buses = {
        sfx: make('sfx'),
        ui: make('ui'),
        ambience: make('ambience'),
        music: make('music'),
      };
    }
    if (this.ctx.state === 'suspended' && !this.muted)
      void this.ctx.resume().catch(() => undefined);
  }

  /** Pauses all sound while the page is hidden (SPEC §9.1). */
  setHidden(hidden: boolean): void {
    this.muted = hidden;
    if (!this.ctx) return;
    if (hidden) void this.ctx.suspend().catch(() => undefined);
    else void this.ctx.resume().catch(() => undefined);
  }

  setBusVolume(bus: BusId, volume: number): void {
    this.busVolume[bus] = volume;
    if (this.buses) this.buses[bus].gain.value = volume;
  }

  play(id: SoundId, options: PlayOptions = {}): void {
    const ctx = this.ctx;
    const buses = this.buses;
    const variants = this.buffers.get(id);
    const recipe = this.recipes.get(id);
    if (!ctx || !buses || !variants || !recipe || ctx.state !== 'running') return;

    // A random variant, never the same one twice in a row.
    let v = this.rng.int(variants.length);
    if (variants.length > 1 && v === this.lastVariant.get(id)) v = (v + 1) % variants.length;
    this.lastVariant.set(id, v);

    this.makeRoom(id, recipe.priority);
    const source = ctx.createBufferSource();
    source.buffer = variants[v];
    source.playbackRate.value = (options.rate ?? 1) * (0.94 + this.rng.float() * 0.12);
    const gain = ctx.createGain();
    gain.gain.value = dbToGain(recipe.gainDb + (options.gainDb ?? 0) + (this.rng.float() * 4 - 2));
    const pan = ctx.createStereoPanner();
    pan.pan.value = Math.max(-1, Math.min(1, options.pan ?? 0));
    source.connect(gain).connect(pan).connect(buses[recipe.bus]);
    const voice: Voice = { id, source, priority: recipe.priority, started: ctx.currentTime };
    this.voices.push(voice);
    source.onended = () => {
      const k = this.voices.indexOf(voice);
      if (k >= 0) this.voices.splice(k, 1);
      pan.disconnect();
    };
    source.start();
  }

  /** Steals the oldest voice of this sound past 4, or the oldest lowest-priority past 32. */
  private makeRoom(id: SoundId, priority: number): void {
    const same = this.voices.filter((v) => v.id === id);
    if (same.length >= MAX_PER_SOUND) this.stop(same[0]);
    if (this.voices.length < MAX_VOICES) return;
    let victim: Voice | null = null;
    for (const v of this.voices) {
      if (v.priority > priority) continue;
      if (
        !victim ||
        v.priority < victim.priority ||
        (v.priority === victim.priority && v.started < victim.started)
      )
        victim = v;
    }
    if (victim) this.stop(victim);
  }

  private stop(voice: Voice): void {
    try {
      voice.source.stop();
    } catch {
      // Already stopped.
    }
    const k = this.voices.indexOf(voice);
    if (k >= 0) this.voices.splice(k, 1);
  }
}
