/**
 * The DOM layer over the game canvas: control hints, corner buttons (language, fullscreen), the
 * rotate-device text and the fatal-error screen. All text comes from i18n and re-renders on a
 * language change.
 */

import type { LanguageCode } from '../config/game.config';
import type { InputDevice } from '../input/types';
import { fullscreenAvailable, isFullscreen, toggleFullscreen } from '../platform/fullscreen';
import { saveSetting } from '../platform/storage';
import { currentLanguage, onLanguageChange, setLanguage, t, type StringKey } from './i18n';

const ICON_FULLSCREEN =
  '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5"/></svg>';
const ICON_EXIT_FULLSCREEN =
  '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5"/></svg>';
const ICON_MOUSE =
  '<svg viewBox="0 0 16 16" aria-hidden="true"><rect x="4" y="1.5" width="8" height="13" rx="4"/><path d="M8 4v3"/></svg>';
const ICON_FINGER =
  '<svg viewBox="0 0 16 16" aria-hidden="true"><circle cx="8" cy="8" r="2.5"/><path d="M2 8h2M12 8h2M8 2v2M8 12v2"/></svg>';

/** Seconds of movement after which the control hint fades. */
const HINT_HIDE_AFTER_S = 1.5;

function el<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  className?: string,
  text?: string,
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

function glyph(content: string, extraClass = '', isSvg = false): HTMLElement {
  const node = el('span', `glyph ${extraClass}`.trim());
  if (isSvg) node.innerHTML = content;
  else node.textContent = content;
  return node;
}

function item(label: StringKey, ...glyphs: HTMLElement[]): HTMLElement {
  const wrap = el('span', 'hint-item');
  const keys = el('span', 'keys');
  keys.append(...glyphs);
  wrap.append(keys, el('span', 'hint-label', t(label)));
  return wrap;
}

export class Shell {
  private readonly root: HTMLElement;
  private readonly hint = el('div', 'hint');
  private readonly focusHint = el('div', 'focus-hint');
  private readonly loading = el('div', 'loading');
  private readonly languageButton = el('button', 'chip');
  private readonly fullscreenButton = el('button', 'chip');
  private readonly corner = el('div', 'corner');
  private device: InputDevice;
  private movedS = 0;
  /** Called on every shell button press, for the UI click sound. */
  onUiClick: (() => void) | null = null;
  private readonly unsubscribe: () => void;

  constructor(root: HTMLElement, device: InputDevice) {
    this.root = root;
    this.device = device;

    const corner = this.corner;
    this.languageButton.type = 'button';
    this.languageButton.dataset.uiControl = '';
    this.languageButton.addEventListener('click', () => {
      this.onUiClick?.();
      const next: LanguageCode = currentLanguage() === 'he' ? 'en' : 'he';
      setLanguage(next);
      saveSetting('lang', next);
    });
    corner.append(this.languageButton);

    if (fullscreenAvailable()) {
      this.fullscreenButton.type = 'button';
      this.fullscreenButton.dataset.uiControl = '';
      this.fullscreenButton.addEventListener('click', () => {
        this.onUiClick?.();
        void toggleFullscreen().then(() => {
          this.renderText();
        });
      });
      document.addEventListener('fullscreenchange', () => {
        this.renderText();
      });
      corner.append(this.fullscreenButton);
    }

    this.focusHint.hidden = true;
    this.loading.hidden = true;
    this.hint.setAttribute('role', 'status');
    root.append(corner, this.hint, this.focusHint, this.loading);
    this.renderText();
    this.unsubscribe = onLanguageChange(() => {
      this.renderText();
    });
  }

  /** Adds a button at the start of the corner controls. */
  addCornerButton(button: HTMLElement): void {
    this.corner.prepend(button);
  }

  /** Switches hints to the device the player just used, and shows them again. */
  setDevice(device: InputDevice): void {
    if (device === this.device) return;
    this.device = device;
    this.movedS = 0;
    this.renderHint();
  }

  /** Call every frame with the seconds the player spent moving; the hint fades once they've got it. */
  notePlayerMoving(seconds: number): void {
    if (this.movedS >= HINT_HIDE_AFTER_S) return;
    this.movedS += seconds;
    this.hint.hidden = this.movedS >= HINT_HIDE_AFTER_S;
  }

  /** Shows or hides the boot message while art is generated. */
  setLoading(visible: boolean): void {
    this.loading.hidden = !visible;
  }

  /** Shows "click the game to use the keyboard" while the page has no keyboard focus. */
  setFocusHint(visible: boolean): void {
    this.focusHint.hidden = !visible;
  }

  /** Replaces everything with an error message (e.g. no WebGL). */
  showFatal(key: StringKey): void {
    const fatal = el('div', 'fatal', t(key));
    fatal.setAttribute('role', 'alert');
    this.root.replaceChildren(fatal);
  }

  dispose(): void {
    this.unsubscribe();
    this.root.replaceChildren();
  }

  private renderText(): void {
    this.languageButton.textContent = t('lang.other');
    this.languageButton.setAttribute('aria-label', t('ui.language'));
    this.languageButton.lang = currentLanguage() === 'he' ? 'en' : 'he';
    const full = isFullscreen();
    this.fullscreenButton.innerHTML = full ? ICON_EXIT_FULLSCREEN : ICON_FULLSCREEN;
    this.fullscreenButton.setAttribute(
      'aria-label',
      t(full ? 'ui.exitFullscreen' : 'ui.fullscreen'),
    );
    this.fullscreenButton.title = t(full ? 'ui.exitFullscreen' : 'ui.fullscreen');
    this.focusHint.textContent = t('hint.focus');
    this.loading.textContent = t('boot.loading');
    const rotate = document.querySelector('#rotate .rotate-text');
    if (rotate) rotate.textContent = t('rotate.message');
    this.renderHint();
  }

  private renderHint(): void {
    const items: HTMLElement[] = [];
    switch (this.device) {
      case 'keyboardMouse':
        items.push(
          item('hint.move', ...['W', 'A', 'S', 'D'].map((k) => el('kbd', undefined, k))),
          item('hint.aim', glyph(ICON_MOUSE, '', true)),
          item('hint.attack', el('kbd', undefined, t('key.click'))),
          item('hint.dash', el('kbd', undefined, t('key.space'))),
          item('hint.guard', el('kbd', undefined, t('key.rightClick'))),
        );
        break;
      case 'gamepad':
        items.push(
          item('hint.move', glyph(t('control.leftStick'), 'stick')),
          item('hint.aim', glyph(t('control.rightStick'), 'stick')),
          item('hint.attack', glyph(t('control.padAttack'), 'stick')),
          item('hint.dash', glyph(t('control.padDash'), 'stick')),
          item('hint.guard', glyph('LT', 'stick')),
        );
        break;
      case 'touch':
        items.push(
          item('hint.touchMove', glyph(ICON_FINGER, 'stick', true)),
          item('hint.touchButtons', glyph(ICON_FINGER, 'stick', true)),
        );
        break;
    }
    this.hint.replaceChildren(...items);
    this.hint.dataset.device = this.device;
    this.hint.hidden = this.movedS >= HINT_HIDE_AFTER_S;
  }
}
