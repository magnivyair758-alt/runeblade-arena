/**
 * In-match screens drawn in HTML (text, RTL and accessibility come free): fighter health, room
 * and wave, the boss bar with its phase notches, title cards, boon cards, results and the red
 * hurt flash. Updated every frame, touching the page only when something changed.
 */

import { BOONS, BOON_COUNT, type BoonDef } from '../content/boons';
import { CINDERHULK } from '../content/enemies';
import { EMBER_FORGE_RUN } from '../content/gauntlet';
import { Button } from '../core/inputFrame';
import type { InputDevice } from '../input/types';
import { OFFER_SIZE, RunPhase } from '../sim/runState';
import type { World } from '../sim/world';
import { t, type StringKey } from './i18n';

const FAMILY_COLOR: Readonly<Record<BoonDef['family'], string>> = {
  fire: '#ff8a3a',
  frost: '#8fe8ff',
  storm: '#c39bff',
  tide: '#5aa0ff',
  arcane: '#ff6ad5',
  blade: '#e9c46a',
  life: '#7be38f',
};
const PICK_BITS = [Button.Spell1, Button.Spell2, Button.Spell3] as const;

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

function time(ticks: number): string {
  const s = Math.floor(ticks / 60);
  return `${String(Math.floor(s / 60))}:${String(s % 60).padStart(2, '0')}`;
}

export class RunUi {
  private readonly root: HTMLDivElement;
  private readonly hp: HTMLDivElement;
  private readonly hpFill: HTMLDivElement;
  private readonly hpText: HTMLSpanElement;
  private readonly room: HTMLDivElement;
  private readonly boss: HTMLDivElement;
  private readonly bossName: HTMLDivElement;
  private readonly bossFill: HTMLDivElement;
  private readonly card: HTMLDivElement;
  private readonly cardTitle: HTMLDivElement;
  private readonly cardSub: HTMLDivElement;
  private readonly boons: HTMLDivElement;
  private readonly boonCards: HTMLButtonElement[] = [];
  private readonly results: HTMLDivElement;
  private readonly hurt: HTMLDivElement;
  private cardUntil = 0;
  private lastPhase = -1;
  private lastRoom = -1;

  constructor(
    parent: HTMLElement,
    private readonly pick: (bits: number) => void,
    private readonly onAgain: () => void,
    private readonly onMenu: () => void,
    private readonly onClick: () => void,
  ) {
    this.root = el('div', 'run-ui', parent);
    this.hurt = el('div', 'hurt-flash', this.root);
    this.hp = el('div', 'hp', this.root);
    this.hpFill = el('div', 'hp-fill', el('div', 'hp-track', this.hp));
    this.hpText = el('span', 'hp-text', this.hp);
    this.room = el('div', 'run-room', this.root);
    this.boss = el('div', 'boss', this.root);
    this.bossName = el('div', 'boss-name', this.boss);
    const track = el('div', 'boss-track', this.boss);
    this.bossFill = el('div', 'boss-fill', track);
    for (const f of CINDERHULK.phases) {
      const notch = el('div', 'boss-notch', track);
      notch.style.insetInlineStart = `${String(f * 100)}%`;
    }
    this.card = el('div', 'title-card', this.root);
    this.cardTitle = el('div', 'title-card-main', this.card);
    this.cardSub = el('div', 'title-card-sub', this.card);
    this.boons = el('div', 'boons', this.root);
    this.boons.dataset.testid = 'boons';
    const head = el('div', 'boons-head', this.boons);
    head.dataset.key = 'run.choose';
    const hint = el('div', 'boons-hint', this.boons);
    hint.dataset.key = 'run.chooseHint';
    const row = el('div', 'boons-row', this.boons);
    for (let k = 0; k < OFFER_SIZE; k++) {
      const b = el('button', 'boon', row);
      b.type = 'button';
      b.dataset.uiControl = '';
      b.dataset.testid = `boon-${String(k)}`;
      b.addEventListener('click', () => {
        this.onClick();
        this.pick(PICK_BITS[k]);
      });
      this.boonCards.push(b);
    }
    this.results = el('div', 'results', this.root);
    this.results.dataset.testid = 'results';
    window.addEventListener('keydown', (e) => {
      if (this.boons.hidden) return;
      const k = ['Digit1', 'Digit2', 'Digit3', 'Numpad1', 'Numpad2', 'Numpad3'].indexOf(e.code) % 3;
      if (k >= 0) this.pick(PICK_BITS[k]);
    });
    this.hideAll();
  }

  private hideAll(): void {
    this.hp.hidden = true;
    this.room.hidden = true;
    this.boss.hidden = true;
    this.card.hidden = true;
    this.boons.hidden = true;
    this.results.hidden = true;
  }

  private titleCard(main: string, sub: string, nowMs: number, seconds: number): void {
    this.cardTitle.textContent = main;
    this.cardSub.textContent = sub;
    this.card.hidden = false;
    this.card.classList.remove('show');
    this.card.getBoundingClientRect(); // restart the animation
    this.card.classList.add('show');
    this.cardUntil = nowMs + seconds * 1000;
  }

  private renderBoons(world: World, slot: number, device: InputDevice): void {
    const keys =
      device === 'gamepad'
        ? ['X', 'Y', 'B']
        : device === 'touch'
          ? ['', '', '']
          : ['1 · Q', '2 · E', '3 · R'];
    for (const node of this.boons.querySelectorAll<HTMLElement>('[data-key]'))
      node.textContent = t(node.dataset.key as StringKey);
    for (let k = 0; k < OFFER_SIZE; k++) {
      const boon = BOONS[world.run.offers[slot * OFFER_SIZE + k]];
      const have = world.boonStacks[slot * BOON_COUNT + boon.id];
      const card = this.boonCards[k];
      card.style.setProperty('--family', FAMILY_COLOR[boon.family]);
      card.replaceChildren();
      el('span', 'boon-key', card).textContent = keys[k];
      el('strong', 'boon-name', card).textContent = t(`${boon.key}.name` as StringKey);
      el('span', 'boon-desc', card).textContent = t(`${boon.key}.desc` as StringKey);
      el('span', 'boon-level', card).textContent =
        have === 0 ? t('run.new') : t('run.level', { n: have + 1, max: boon.max });
    }
  }

  private renderResults(world: World, slot: number): void {
    const victory = world.run.phase === RunPhase.Victory;
    this.results.replaceChildren();
    this.results.classList.toggle('victory', victory);
    el('h2', 'results-title', this.results).textContent = t(victory ? 'run.victory' : 'run.defeat');
    const list = el('dl', 'results-stats', this.results);
    const rows: [StringKey, string][] = [
      ['run.time', time(world.run.ticks)],
      ['run.kills', String(world.run.kills)],
      ['run.reactions', String(world.run.reactions)],
      ['run.damage', String(Math.round(world.run.damage[slot]))],
    ];
    for (const [key, value] of rows) {
      el('dt', '', list).textContent = t(key);
      el('dd', '', list).textContent = value;
    }
    const buttons = el('div', 'results-buttons', this.results);
    const again = el('button', 'chip results-again', buttons);
    again.type = 'button';
    again.dataset.uiControl = '';
    again.textContent = t('run.again');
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

  /** Per frame. `gauntlet` false hides the run parts (Training, Battleground). */
  update(
    world: World,
    slot: number,
    gauntlet: boolean,
    device: InputDevice,
    hurtFlash: number,
    nowMs: number,
  ): void {
    const a = world.actors;
    const f = world.playerActor[slot];
    this.hurt.style.opacity = hurtFlash > 0.01 ? String(hurtFlash * 0.8) : '0';
    this.hp.hidden = f < 0 || (world.training && !gauntlet);
    if (f >= 0) {
      const share = Math.max(0, a.hp[f] / a.maxHp[f]);
      const text = `${String(Math.ceil(Math.max(0, a.hp[f])))} / ${String(a.maxHp[f])}`;
      if (this.hpText.textContent !== text) {
        this.hpText.textContent = text;
        this.hpFill.style.width = `${String(share * 100)}%`;
        this.hp.classList.toggle('low', share < 0.3);
      }
    }
    if (!gauntlet) {
      this.room.hidden = true;
      this.boss.hidden = true;
      this.boons.hidden = true;
      this.results.hidden = true;
      if (nowMs > this.cardUntil) this.card.hidden = true;
      this.lastPhase = -1;
      return;
    }
    const run = world.run;
    const plan = EMBER_FORGE_RUN[run.room];
    const roomText = plan.boss
      ? `${t('arena.emberForge')} · ${t('run.bossRoom')}`
      : `${t('run.room', { n: run.room + 1, total: EMBER_FORGE_RUN.length })} · ${t('run.wave', { n: Math.max(1, run.wave) })}`;
    if (this.room.textContent !== roomText) this.room.textContent = roomText;
    this.room.hidden = false;
    // Boss bar.
    const boss = run.boss;
    const bossAlive = boss >= 0 && a.alive[boss] === 1;
    this.boss.hidden = !bossAlive;
    if (bossAlive) {
      this.bossName.textContent = t('boss.cinderhulk');
      this.bossFill.style.width = `${String(Math.max(0, (a.hp[boss] / a.maxHp[boss]) * 100))}%`;
    }
    // Phase changes: title cards, boons, results.
    if (run.phase !== this.lastPhase || run.room !== this.lastRoom) {
      this.lastPhase = run.phase;
      this.lastRoom = run.room;
      this.boons.hidden = run.phase !== RunPhase.Choose;
      this.results.hidden = run.phase !== RunPhase.Victory && run.phase !== RunPhase.Defeat;
      if (run.phase === RunPhase.Intro) {
        if (plan.boss) this.titleCard(t('boss.cinderhulk'), t('boss.cinderhulkTitle'), nowMs, 3);
        else
          this.titleCard(
            t('arena.emberForge'),
            t('run.room', { n: run.room + 1, total: EMBER_FORGE_RUN.length }),
            nowMs,
            2,
          );
      } else if (run.phase === RunPhase.Clear) {
        this.titleCard(t('run.cleared'), '', nowMs, 1.5);
      } else if (run.phase === RunPhase.Travel && run.picked[slot] >= 0) {
        // Simple mode: the boon came with the cleared room; name it on a card.
        const boon = BOONS[world.run.offers[slot * OFFER_SIZE + run.picked[slot]]];
        this.titleCard(
          t(`${boon.key}.name` as StringKey),
          t(`${boon.key}.desc` as StringKey),
          nowMs,
          2,
        );
      } else if (run.phase === RunPhase.Choose) {
        this.renderBoons(world, slot, device);
      } else if (run.phase === RunPhase.Victory || run.phase === RunPhase.Defeat) {
        this.renderResults(world, slot);
      }
    }
    if (nowMs > this.cardUntil) this.card.hidden = true;
  }

  /** Hides everything (back to the menu). */
  reset(): void {
    this.hideAll();
    this.lastPhase = -1;
    this.lastRoom = -1;
  }
}
