/**
 * Gauntlet run state (SPEC §6.1), kept in typed arrays so it hashes and (later) snapshots like
 * the rest of the world. The logic that advances it lives in systems/run.ts.
 */

import { MAX_PLAYERS } from '../config/constants';

export const RunPhase = {
  /** Training and other modes without a run. */
  None: 0,
  /** Room title; players can move, no enemies yet. */
  Intro: 1,
  Fight: 2,
  /** Room cleared: a moment to breathe, then boons. */
  Clear: 3,
  /** Picking 1 of 3 boons; the world holds still. */
  Choose: 4,
  /** Fade to the next room. */
  Travel: 5,
  Victory: 6,
  Defeat: 7,
} as const;

export type RunPhaseId = (typeof RunPhase)[keyof typeof RunPhase];

export const OFFER_SIZE = 3;
export const PENDING_CAPACITY = 40;

const F = {
  phase: 0,
  room: 1,
  wave: 2,
  timer: 3,
  waveTimer: 4,
  ticks: 5,
  kills: 6,
  reactions: 7,
  boss: 8,
  waveSize: 9,
  seed: 10,
} as const;

export class RunState {
  /** Scalar fields (see the accessors). */
  readonly ints = new Int32Array(12);
  /** Boon offers per slot (OFFER_SIZE each, boon ids). */
  readonly offers = new Uint8Array(MAX_PLAYERS * OFFER_SIZE);
  /** Offer index each slot picked, -1 while choosing. */
  readonly picked = new Int8Array(MAX_PLAYERS);
  /** Damage dealt per slot this run. */
  readonly damage = new Float64Array(MAX_PLAYERS);
  /** Enemies marked to arrive: species, position and arrival tick. */
  readonly spawnSpecies = new Uint8Array(PENDING_CAPACITY);
  readonly spawnX = new Float64Array(PENDING_CAPACITY);
  readonly spawnY = new Float64Array(PENDING_CAPACITY);
  readonly spawnAt = new Int32Array(PENDING_CAPACITY);
  pendingCount = 0;

  get phase(): RunPhaseId {
    return this.ints[F.phase] as RunPhaseId;
  }
  set phase(v: RunPhaseId) {
    this.ints[F.phase] = v;
    this.ints[F.timer] = 0;
  }
  /** Room index in the run plan. */
  get room(): number {
    return this.ints[F.room];
  }
  set room(v: number) {
    this.ints[F.room] = v;
  }
  /** Waves started in this room. */
  get wave(): number {
    return this.ints[F.wave];
  }
  set wave(v: number) {
    this.ints[F.wave] = v;
  }
  /** Ticks in the current phase. */
  get timer(): number {
    return this.ints[F.timer];
  }
  set timer(v: number) {
    this.ints[F.timer] = v;
  }
  /** Ticks since the current wave started. */
  get waveTimer(): number {
    return this.ints[F.waveTimer];
  }
  set waveTimer(v: number) {
    this.ints[F.waveTimer] = v;
  }
  /** Ticks of play in this run (holds still while choosing). */
  get ticks(): number {
    return this.ints[F.ticks];
  }
  set ticks(v: number) {
    this.ints[F.ticks] = v;
  }
  get kills(): number {
    return this.ints[F.kills];
  }
  set kills(v: number) {
    this.ints[F.kills] = v;
  }
  get reactions(): number {
    return this.ints[F.reactions];
  }
  set reactions(v: number) {
    this.ints[F.reactions] = v;
  }
  /** Actor index of the boss, -1 when none. */
  get boss(): number {
    return this.ints[F.boss];
  }
  set boss(v: number) {
    this.ints[F.boss] = v;
  }
  /** Enemies in the current wave. */
  get waveSize(): number {
    return this.ints[F.waveSize];
  }
  set waveSize(v: number) {
    this.ints[F.waveSize] = v;
  }

  /** True when the world holds still (boon choice, travel, end screens). */
  holding(): boolean {
    const p = this.phase;
    return (
      p === RunPhase.Choose ||
      p === RunPhase.Travel ||
      p === RunPhase.Victory ||
      p === RunPhase.Defeat
    );
  }

  reset(): void {
    this.ints.fill(0);
    this.ints[F.boss] = -1;
    this.offers.fill(0);
    this.picked.fill(-1);
    this.damage.fill(0);
    this.pendingCount = 0;
  }

  byteViews(): readonly Uint8Array[] {
    return [
      this.ints,
      this.offers,
      this.picked,
      this.damage,
      this.spawnSpecies,
      this.spawnX,
      this.spawnY,
      this.spawnAt,
    ].map((a) => new Uint8Array(a.buffer, a.byteOffset, a.byteLength));
  }
}
