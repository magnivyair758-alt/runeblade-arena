/** A small labelled button in the chip style; its label follows the language. */

import { onLanguageChange, t, type StringKey } from './i18n';

export function makeChip(testId: string, label: StringKey, onClick: () => void): HTMLButtonElement {
  const chip = document.createElement('button');
  chip.type = 'button';
  chip.className = 'chip';
  chip.dataset.uiControl = '';
  chip.dataset.testid = testId;
  const render = (): void => {
    chip.textContent = t(label);
  };
  render();
  onLanguageChange(render);
  chip.addEventListener('click', onClick);
  return chip;
}
