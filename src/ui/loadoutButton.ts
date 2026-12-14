/**
 * Training's loadout button: cycles the training loadouts (SPEC §5.4), so every weapon, spell and
 * reaction can be tried. The new loadout applies between ticks, like a menu choice.
 */

import type { Loadout } from '../content/loadouts';
import { onLanguageChange, t, type StringKey } from './i18n';

export class LoadoutButton {
  readonly element = document.createElement('button');
  private index = 0;

  constructor(
    private readonly loadouts: readonly Loadout[],
    private readonly apply: (loadout: Loadout) => void,
    private readonly onClick: () => void,
  ) {
    this.element.type = 'button';
    this.element.className = 'chip loadout-chip';
    this.element.dataset.uiControl = '';
    this.element.dataset.testid = 'loadout-button';
    this.element.addEventListener('click', () => {
      this.onClick();
      this.next();
    });
    onLanguageChange(() => {
      this.render();
    });
    this.render();
  }

  /** Switches to the next loadout. */
  next(): void {
    this.select((this.index + 1) % this.loadouts.length);
  }

  select(index: number): void {
    this.index = index;
    this.apply(this.loadouts[index]);
    this.render();
  }

  private render(): void {
    const loadout = this.loadouts[this.index];
    this.element.textContent = t('ui.loadout', { name: t(loadout.nameKey as StringKey) });
    this.element.title = t('ui.loadoutHint');
    this.element.setAttribute(
      'aria-label',
      `${t('ui.loadoutHint')}: ${t(loadout.nameKey as StringKey)}`,
    );
  }
}
