/**
 * Main menu (SPEC §12.1, a first version): pick a mode. Opens at start and with Escape or the
 * Menu button; Resume returns to the current game.
 */

import { onLanguageChange, t, type StringKey } from './i18n';

export type ModeId = 'gauntlet' | 'battleground' | 'training';

interface Entry {
  readonly mode: ModeId;
  readonly title: StringKey;
  readonly desc: StringKey;
}

const ENTRIES: readonly Entry[] = [
  { mode: 'gauntlet', title: 'menu.gauntlet', desc: 'menu.gauntletDesc' },
  { mode: 'battleground', title: 'menu.battleground', desc: 'menu.battlegroundDesc' },
  { mode: 'training', title: 'menu.training', desc: 'menu.trainingDesc' },
];

export class Menu {
  readonly element = document.createElement('div');
  private readonly resume = document.createElement('button');
  private readonly title = document.createElement('h1');
  private readonly tagline = document.createElement('p');
  private readonly extras = document.createElement('div');
  private readonly cards: { entry: Entry; button: HTMLButtonElement }[] = [];
  private open = false;

  constructor(
    parent: HTMLElement,
    private readonly onPick: (mode: ModeId) => void,
    private readonly onResume: () => void,
    private readonly onClick: () => void,
  ) {
    this.element.className = 'menu';
    this.element.hidden = true;
    this.element.dataset.testid = 'menu';
    const panel = document.createElement('div');
    panel.className = 'menu-panel';
    this.title.className = 'menu-title';
    this.tagline.className = 'menu-tagline';
    panel.append(this.title, this.tagline);
    const list = document.createElement('div');
    list.className = 'menu-modes';
    for (const entry of ENTRIES) {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = `menu-mode menu-${entry.mode}`;
      button.dataset.uiControl = '';
      button.dataset.testid = `mode-${entry.mode}`;
      button.addEventListener('click', () => {
        this.onClick();
        this.hide();
        this.onPick(entry.mode);
      });
      list.append(button);
      this.cards.push({ entry, button });
    }
    this.resume.type = 'button';
    this.resume.className = 'chip menu-resume';
    this.resume.dataset.uiControl = '';
    this.resume.addEventListener('click', () => {
      this.onClick();
      this.hide();
      this.onResume();
    });
    this.extras.className = 'menu-extras';
    this.extras.append(this.resume);
    panel.append(list, this.extras);
    this.element.append(panel);
    parent.append(this.element);
    onLanguageChange(() => {
      this.render();
    });
    this.render();
  }

  get isOpen(): boolean {
    return this.open;
  }

  show(canResume: boolean): void {
    this.open = true;
    this.resume.hidden = !canResume;
    this.element.hidden = false;
    this.cards[0].button.focus({ preventScroll: true });
  }

  /** Moves a control (the loadout chip) into the menu, next to Resume. */
  dock(control: HTMLElement): void {
    this.extras.prepend(control);
  }

  hide(): void {
    this.open = false;
    this.element.hidden = true;
  }

  private render(): void {
    this.title.textContent = t('menu.title');
    this.tagline.textContent = t('menu.tagline');
    this.resume.textContent = t('menu.resume');
    for (const { entry, button } of this.cards) {
      button.replaceChildren();
      const name = document.createElement('strong');
      name.textContent = t(entry.title);
      const desc = document.createElement('span');
      desc.textContent = t(entry.desc);
      button.append(name, desc);
    }
  }
}
