/**
 * Settings (SPEC §12, first part): music and sound volume, screen shake strength and vibration,
 * kept in this browser. A panel opens from the menu; changes apply at once.
 */

import { onLanguageChange, t, type StringKey } from './i18n';

export interface Settings {
  music: number;
  sfx: number;
  shake: number;
  haptics: boolean;
}

const STORAGE_KEY = 'runeblade.settings.v1';
const DEFAULTS: Settings = { music: 0.8, sfx: 1, shake: 1, haptics: true };

export function loadSettings(): Settings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { ...DEFAULTS };
    const parsed = JSON.parse(raw) as Partial<Settings>;
    const num = (v: unknown, d: number): number =>
      typeof v === 'number' && v >= 0 && v <= 1 ? v : d;
    return {
      music: num(parsed.music, DEFAULTS.music),
      sfx: num(parsed.sfx, DEFAULTS.sfx),
      shake: num(parsed.shake, DEFAULTS.shake),
      haptics: typeof parsed.haptics === 'boolean' ? parsed.haptics : DEFAULTS.haptics,
    };
  } catch {
    return { ...DEFAULTS };
  }
}

function saveSettings(s: Settings): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(s));
  } catch {
    // Storage refused (private mode): settings last for this visit.
  }
}

type SliderKey = 'music' | 'sfx' | 'shake';
const SLIDERS: readonly { key: SliderKey; label: StringKey }[] = [
  { key: 'music', label: 'settings.music' },
  { key: 'sfx', label: 'settings.sfx' },
  { key: 'shake', label: 'settings.shake' },
];

export class SettingsPanel {
  readonly element = document.createElement('div');
  private readonly title = document.createElement('h2');
  private readonly labels: { node: HTMLElement; key: StringKey }[] = [];
  private readonly close = document.createElement('button');
  private readonly vibration = document.createElement('input');

  constructor(
    parent: HTMLElement,
    private readonly settings: Settings,
    private readonly apply: (s: Settings) => void,
    private readonly onClick: () => void,
  ) {
    this.element.className = 'settings';
    this.element.hidden = true;
    this.element.dataset.testid = 'settings';
    const panel = document.createElement('div');
    panel.className = 'settings-panel';
    this.title.className = 'settings-title';
    panel.append(this.title);
    for (const { key, label } of SLIDERS) {
      const row = document.createElement('label');
      row.className = 'settings-row';
      const name = document.createElement('span');
      this.labels.push({ node: name, key: label });
      const input = document.createElement('input');
      input.type = 'range';
      input.dir = 'ltr';
      input.min = '0';
      input.max = '100';
      input.step = '5';
      input.value = String(Math.round(settings[key] * 100));
      input.dataset.uiControl = '';
      input.dataset.testid = `setting-${key}`;
      input.addEventListener('input', () => {
        this.settings[key] = Number(input.value) / 100;
        this.changed();
      });
      row.append(name, input);
      panel.append(row);
    }
    const row = document.createElement('label');
    row.className = 'settings-row';
    const name = document.createElement('span');
    this.labels.push({ node: name, key: 'settings.vibration' });
    this.vibration.type = 'checkbox';
    this.vibration.checked = settings.haptics;
    this.vibration.dataset.uiControl = '';
    this.vibration.addEventListener('change', () => {
      this.settings.haptics = this.vibration.checked;
      this.changed();
      this.onClick();
    });
    row.append(name, this.vibration);
    panel.append(row);
    this.close.type = 'button';
    this.close.className = 'chip';
    this.close.dataset.uiControl = '';
    this.close.addEventListener('click', () => {
      this.onClick();
      this.hide();
    });
    panel.append(this.close);
    this.element.append(panel);
    parent.append(this.element);
    onLanguageChange(() => {
      this.render();
    });
    this.render();
    this.apply(this.settings);
  }

  /** Adds a control (the bot difficulty chip) above Done. */
  addControl(control: HTMLElement): void {
    this.close.before(control);
  }

  get isOpen(): boolean {
    return !this.element.hidden;
  }

  show(): void {
    this.element.hidden = false;
    this.close.focus({ preventScroll: true });
  }

  hide(): void {
    this.element.hidden = true;
  }

  private changed(): void {
    saveSettings(this.settings);
    this.apply(this.settings);
  }

  private render(): void {
    this.title.textContent = t('settings.title');
    this.close.textContent = t('settings.done');
    for (const { node, key } of this.labels) node.textContent = t(key);
  }
}
