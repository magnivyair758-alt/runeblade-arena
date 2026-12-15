/**
 * The menu's bot difficulty chip: cycles Easy, Normal, Hard and Nightmare; the choice is kept
 * in this browser and applies to the next Battleground.
 */

import type { Difficulty } from '../game/bots';
import { onLanguageChange, t } from './i18n';

const LEVELS: readonly Difficulty[] = ['easy', 'normal', 'hard', 'nightmare'];
const STORAGE_KEY = 'runeblade.botDifficulty';

function load(): Difficulty {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    return LEVELS.find((level) => level === saved) ?? 'normal';
  } catch {
    return 'normal';
  }
}

export class DifficultyChip {
  readonly element = document.createElement('button');
  private level: Difficulty = load();

  constructor(
    private readonly apply: (level: Difficulty) => void,
    private readonly onClick: () => void,
  ) {
    this.element.type = 'button';
    this.element.className = 'chip';
    this.element.dataset.uiControl = '';
    this.element.dataset.testid = 'difficulty-button';
    this.element.addEventListener('click', () => {
      this.onClick();
      this.level = LEVELS[(LEVELS.indexOf(this.level) + 1) % LEVELS.length];
      try {
        localStorage.setItem(STORAGE_KEY, this.level);
      } catch {
        // Storage refused (private mode): the choice lasts for this visit.
      }
      this.render();
    });
    onLanguageChange(() => {
      this.render();
    });
    this.render();
  }

  private render(): void {
    this.element.textContent = t('menu.bots', { level: t(`difficulty.${this.level}`) });
    this.apply(this.level);
  }
}
