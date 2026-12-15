/**
 * Battleground state (SPEC §6.1 Versus): rounds, wins per slot, phase. Typed arrays, hashed.
 */

import { MAX_PLAYERS } from '../config/constants';

export const VersusPhase = {
  None: 0,
  /** "Round N" and "Fight!": everyone holds still. */
  Intro: 1,
  Fight: 2,
  /** One fighter left: a moment to enjoy it, then the next round. */
  RoundEnd: 3,
  MatchEnd: 4,
} as const;

export type VersusPhaseId = (typeof VersusPhase)[keyof typeof VersusPhase];

export const ROUNDS_TO_WIN = 3;

export class VersusState {
  /** phase, round (from 1), timer, round winner slot (-1 draw), match winner slot. */
  readonly ints = new Int32Array(5);
  readonly wins = new Uint8Array(MAX_PLAYERS);
  /** Knockouts dealt per slot this match. */
  readonly kos = new Uint8Array(MAX_PLAYERS);

  get phase(): VersusPhaseId {
    return this.ints[0] as VersusPhaseId;
  }
  set phase(v: VersusPhaseId) {
    this.ints[0] = v;
    this.ints[2] = 0;
  }
  get round(): number {
    return this.ints[1];
  }
  set round(v: number) {
    this.ints[1] = v;
  }
  get timer(): number {
    return this.ints[2];
  }
  set timer(v: number) {
    this.ints[2] = v;
  }
  get roundWinner(): number {
    return this.ints[3];
  }
  set roundWinner(v: number) {
    this.ints[3] = v;
  }
  get matchWinner(): number {
    return this.ints[4];
  }
  set matchWinner(v: number) {
    this.ints[4] = v;
  }

  holding(): boolean {
    return this.phase === VersusPhase.Intro || this.phase === VersusPhase.MatchEnd;
  }

  reset(): void {
    this.ints.fill(0);
    this.ints[3] = -1;
    this.ints[4] = -1;
    this.wins.fill(0);
    this.kos.fill(0);
  }

  byteViews(): readonly Uint8Array[] {
    return [this.ints, this.wins, this.kos].map(
      (a) => new Uint8Array(a.buffer, a.byteOffset, a.byteLength),
    );
  }
}
