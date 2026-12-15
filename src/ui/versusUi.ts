/**
 * Battleground screens: the scoreboard (round pips per fighter), round cards ("Round 2",
 * "Fight!", who took the round) and the match results with knockouts. HTML like RunUi.
 */

import { TEAM_STYLES } from '../config/colors';
import type { World } from '../sim/world';
import { ROUNDS_TO_WIN, VersusPhase } from '../sim/versusState';
import { t, type StringKey } from './i18n';

const NAME_KEYS: readonly StringKey[] = ['vs.you', 'vs.bot1', 'vs.bot2', 'vs.bot3'];

function el<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  className: string,
  parent?: HTMLElement,
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  node.className = className;
  parent?.append(node);
  return node;
}

const hex = (color: number): string => `#${color.toString(16).padStart(6, '0')}`;

/** Display name of a fighter slot. */
export function fighterName(slot: number): string {
  return t(NAME_KEYS[slot] ?? 'vs.bot1');
}

export class VersusUi {
  private readonly root: HTMLDivElement;
  private readonly board: HTMLDivElement;
  private readonly rows: { row: HTMLDivElement; pips: HTMLSpanElement[]; name: HTMLSpanElement }[] =
    [];
  private readonly card: HTMLDivElement;
  private readonly cardTitle: HTMLDivElement;
  private readonly cardSub: HTMLDivElement;
  private readonly results: HTMLDivElement;
  private lastPhase = -1;
  private lastRound = -1;
  private cardUntil = 0;

  constructor(
    parent: HTMLElement,
    private readonly onAgain: () => void,
    private readonly onMenu: () => void,
    private readonly onClick: () => void,
  ) {
    this.root = el('div', 'versus-ui', parent);
    this.board = el('div', 'vs-board', this.root);
    this.board.dataset.testid = 'scoreboard';
    for (let slot = 0; slot < 4; slot++) {
      const row = el('div', 'vs-row', this.board);
      row.style.setProperty('--team', hex(TEAM_STYLES[slot].color));
      el('span', 'vs-dot', row);
      const name = el('span', 'vs-name', row);
      const pipBox = el('span', 'vs-pips', row);
      const pips: HTMLSpanElement[] = [];
      for (let k = 0; k < ROUNDS_TO_WIN; k++) pips.push(el('span', 'vs-pip', pipBox));
      this.rows.push({ row, pips, name });
    }
    this.card = el('div', 'title-card vs-card', this.root);
    this.cardTitle = el('div', 'title-card-main', this.card);
    this.cardSub = el('div', 'title-card-sub', this.card);
    this.results = el('div', 'results', this.root);
    this.results.dataset.testid = 'vs-results';
    this.reset();
  }

  private showCard(main: string, sub: string, nowMs: number, seconds: number, color = ''): void {
    this.cardTitle.textContent = main;
    this.cardSub.textContent = sub;
    this.card.style.setProperty('--accent', color || '#ffe3a3');
    this.card.hidden = false;
    this.card.classList.remove('show');
    this.card.getBoundingClientRect(); // restart the animation
    this.card.classList.add('show');
    this.cardUntil = nowMs + seconds * 1000;
  }

  private renderResults(world: World, slot: number): void {
    const v = world.versus;
    const won = v.matchWinner === slot;
    this.results.replaceChildren();
    this.results.classList.toggle('victory', won);
    el('h2', 'results-title', this.results).textContent = won
      ? t('vs.champion')
      : t('vs.winner', { name: fighterName(v.matchWinner) });
    const list = el('dl', 'results-stats', this.results);
    const order = [0, 1, 2, 3]
      .filter((s) => world.playerActor[s] >= 0)
      .sort((x, y) => v.wins[y] - v.wins[x] || v.kos[y] - v.kos[x]);
    for (const s of order) {
      el('dt', '', list).textContent = fighterName(s);
      el('dd', '', list).textContent = t('vs.line', { wins: v.wins[s], kos: v.kos[s] });
    }
    const buttons = el('div', 'results-buttons', this.results);
    const again = el('button', 'chip results-again', buttons);
    again.type = 'button';
    again.dataset.uiControl = '';
    again.textContent = t('vs.again');
    again.addEventListener('click', () => {
      this.onClick();
      this.onAgain();
    });
    const menu = el('button', 'chip', buttons);
    menu.type = 'button';
    menu.dataset.uiControl = '';
    menu.textContent = t('run.menu');
    menu.addEventListener('click', () => {
      this.onClick();
      this.onMenu();
    });
    again.focus({ preventScroll: true });
  }

  /** Per frame; `active` false hides everything (other modes). */
  update(world: World, slot: number, active: boolean, nowMs: number): void {
    const v = world.versus;
    this.root.hidden = !active || v.phase === VersusPhase.None;
    if (this.root.hidden) return;
    for (let s = 0; s < this.rows.length; s++) {
      const r = this.rows[s];
      const f = world.playerActor[s];
      r.row.hidden = f < 0;
      if (f < 0) continue;
      const name = fighterName(s);
      if (r.name.textContent !== name) r.name.textContent = name;
      r.row.classList.toggle('down', world.actors.hp[f] <= 0);
      r.row.classList.toggle('me', s === slot);
      for (let k = 0; k < r.pips.length; k++) r.pips[k].classList.toggle('won', k < v.wins[s]);
    }
    if (v.phase !== this.lastPhase || v.round !== this.lastRound) {
      this.lastPhase = v.phase;
      this.lastRound = v.round;
      this.results.hidden = v.phase !== VersusPhase.MatchEnd;
      if (v.phase === VersusPhase.Intro) {
        this.showCard(
          t('vs.round', { n: v.round }),
          t('vs.firstTo', { n: ROUNDS_TO_WIN }),
          nowMs,
          1.6,
        );
      } else if (v.phase === VersusPhase.Fight) {
        this.showCard(t('vs.fight'), '', nowMs, 0.8);
      } else if (v.phase === VersusPhase.RoundEnd) {
        const w = v.roundWinner;
        this.showCard(
          w < 0
            ? t('vs.draw')
            : w === slot
              ? t('vs.youTake')
              : t('vs.takes', { name: fighterName(w) }),
          '',
          nowMs,
          2.2,
          w >= 0 ? hex(TEAM_STYLES[w].color) : '',
        );
      } else if (v.phase === VersusPhase.MatchEnd) {
        this.card.hidden = true;
        this.renderResults(world, slot);
      }
    }
    if (nowMs > this.cardUntil) this.card.hidden = true;
  }

  reset(): void {
    this.root.hidden = true;
    this.card.hidden = true;
    this.results.hidden = true;
    this.lastPhase = -1;
    this.lastRound = -1;
  }
}
