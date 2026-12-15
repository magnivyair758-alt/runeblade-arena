/**
 * Music player (SPEC §9.3): plays a theme's stems as synchronized loops and fades them in and
 * out on bar boundaries as combat intensity changes; crossfades between themes; ducks under big
 * impacts (-6 dB for 300 ms, SPEC §9.1). Stems render in the background once sound is on.
 */

import type { AudioEngine } from '../engine';
import { renderStem, THEMES, timing, type StemId, type ThemeId } from './themes';

/** Mix level of each stem. */
const STEM_LEVEL: Readonly<Record<StemId, number>> = {
  pad: 0.7,
  bass: 0.8,
  perc: 0.7,
  arp: 0.45,
  boss: 0.85,
  bells: 0.6,
};
/** Lowest intensity (0-3) at which a combat stem plays. */
const STEM_FROM: Readonly<Record<StemId, number>> = {
  pad: 0,
  bass: 1,
  perc: 2,
  arp: 3,
  boss: 9,
  bells: 0,
};
const MASTER = 0.55;
const DUCK = 0.5; // -6 dB
const CROSSFADE_S = 1.6;

interface Playing {
  readonly theme: ThemeId;
  readonly start: number;
  readonly out: GainNode;
  readonly stems: Map<StemId, { source: AudioBufferSourceNode; gain: GainNode; on: boolean }>;
}

export class MusicPlayer {
  private readonly stems = new Map<ThemeId, Map<StemId, AudioBuffer>>();
  private master: GainNode | null = null;
  private playing: Playing | null = null;
  private wantTheme: ThemeId | null = null;
  private wantIntensity = 0;
  private wantBoss = false;
  private shownIntensity = -1;
  private shownBoss = false;
  private preparing = false;

  constructor(private readonly engine: AudioEngine) {}

  /** True once every theme's stems are rendered. */
  get ready(): boolean {
    return this.stems.size === Object.keys(THEMES).length;
  }

  /** Renders every theme's stems, a stem at a time, yielding between them. */
  async prepare(): Promise<void> {
    if (typeof OfflineAudioContext === 'undefined') return;
    for (const def of Object.values(THEMES)) {
      const map = new Map<StemId, AudioBuffer>();
      for (const stem of def.stems) {
        map.set(stem, await renderStem(def, stem));
        await new Promise((resolve) => setTimeout(resolve, 0));
      }
      this.stems.set(def.id, map);
    }
  }

  /** What should play: a theme (null for silence), combat intensity 0-3 and the boss layer. */
  setScene(theme: ThemeId | null, intensity: number, boss: boolean): void {
    this.wantTheme = theme;
    this.wantIntensity = intensity;
    this.wantBoss = boss;
    this.apply();
  }

  /** Lowers the music for a moment under a big impact. */
  duck(): void {
    const ctx = this.engine.context;
    if (!ctx || !this.master) return;
    const g = this.master.gain;
    const now = ctx.currentTime;
    g.cancelScheduledValues(now);
    g.setValueAtTime(g.value, now);
    g.linearRampToValueAtTime(MASTER * DUCK, now + 0.03);
    g.linearRampToValueAtTime(MASTER, now + 0.33);
  }

  private apply(): void {
    const ctx = this.engine.context;
    const bus = this.engine.bus('music');
    if (!ctx || !bus || ctx.state !== 'running') return;
    // Render only once sound is on (after a gesture), so silent sessions spend nothing on it.
    if (!this.preparing && this.engine.ready) {
      this.preparing = true;
      void this.prepare().catch(() => undefined);
    }
    if (!this.master) {
      this.master = ctx.createGain();
      this.master.gain.value = MASTER;
      this.master.connect(bus);
    }
    const current = this.playing;
    if (this.wantTheme !== (current?.theme ?? null)) {
      if (this.wantTheme && !this.stems.has(this.wantTheme)) return; // still rendering
      if (current) this.fadeOut(ctx, current);
      this.playing = this.wantTheme ? this.begin(ctx, this.wantTheme) : null;
      this.shownIntensity = -1;
    }
    const playing = this.playing;
    if (!playing) return;
    if (this.wantIntensity === this.shownIntensity && this.wantBoss === this.shownBoss) return;
    this.shownIntensity = this.wantIntensity;
    this.shownBoss = this.wantBoss;
    // Changes land on the next bar line and fade over half a bar.
    const { bar } = timing(THEMES[playing.theme]);
    const since = Math.max(0, ctx.currentTime - playing.start);
    const at = playing.start + Math.ceil((since + 0.05) / bar) * bar;
    const menu = playing.theme === 'menu';
    for (const [stem, voice] of playing.stems) {
      const on = menu || (stem === 'boss' ? this.wantBoss : this.wantIntensity >= STEM_FROM[stem]);
      if (on === voice.on) continue;
      voice.on = on;
      const g = voice.gain.gain;
      g.cancelScheduledValues(at);
      g.setValueAtTime(on ? 0 : STEM_LEVEL[stem], at);
      g.linearRampToValueAtTime(on ? STEM_LEVEL[stem] : 0, at + bar * 0.5);
    }
  }

  private begin(ctx: AudioContext, theme: ThemeId): Playing {
    const out = ctx.createGain();
    out.gain.setValueAtTime(0, ctx.currentTime);
    out.gain.linearRampToValueAtTime(1, ctx.currentTime + CROSSFADE_S);
    out.connect(this.master as GainNode);
    const start = ctx.currentTime + 0.08;
    const stems = new Map<StemId, { source: AudioBufferSourceNode; gain: GainNode; on: boolean }>();
    for (const [stem, buffer] of this.stems.get(theme) ?? []) {
      const source = ctx.createBufferSource();
      source.buffer = buffer;
      source.loop = true;
      const gain = ctx.createGain();
      gain.gain.value = 0;
      source.connect(gain).connect(out);
      source.start(start);
      stems.set(stem, { source, gain, on: false });
    }
    return { theme, start, out, stems };
  }

  private fadeOut(ctx: AudioContext, playing: Playing): void {
    const now = ctx.currentTime;
    playing.out.gain.cancelScheduledValues(now);
    playing.out.gain.setValueAtTime(playing.out.gain.value, now);
    playing.out.gain.linearRampToValueAtTime(0, now + CROSSFADE_S);
    for (const { source } of playing.stems.values()) {
      try {
        source.stop(now + CROSSFADE_S + 0.05);
      } catch {
        // Already stopped.
      }
    }
    setTimeout(
      () => {
        playing.out.disconnect();
      },
      (CROSSFADE_S + 0.2) * 1000,
    );
  }
}
