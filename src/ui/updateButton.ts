/**
 * The Update button in the corner of the Android app (DECISIONS D-025). It checks for a newer test
 * build at start and marks itself when one exists; a tap checks again, downloads and installs.
 */

import { UPDATES } from '../config/updates';
import { findUpdate, installUpdate, updatesSupported, type Release } from '../platform/updater';
import { onLanguageChange, t, type StringKey } from './i18n';

type State =
  | { kind: 'idle' }
  | { kind: 'available'; release: Release }
  | { kind: 'busy'; key: StringKey; percent?: number }
  | { kind: 'message'; key: StringKey };

export class UpdateButton {
  readonly element = document.createElement('button');
  private state: State = { kind: 'idle' };
  private messageTimer = 0;

  constructor(private readonly onClick: () => void) {
    this.element.type = 'button';
    this.element.className = 'chip update-chip';
    this.element.dataset.uiControl = '';
    this.element.dataset.testid = 'update-button';
    this.element.addEventListener('click', () => {
      this.onClick();
      void this.run();
    });
    onLanguageChange(() => {
      this.render();
    });
    this.render();
  }

  /** Creates the button only inside the Android app. */
  static create(onClick: () => void): UpdateButton | null {
    return updatesSupported() ? new UpdateButton(onClick) : null;
  }

  /** Quiet check at start: marks the button when a newer build exists. */
  async checkQuietly(): Promise<void> {
    try {
      const release = await findUpdate();
      if (release && this.state.kind === 'idle') this.set({ kind: 'available', release });
    } catch {
      // Offline or rate-limited: the button still works on tap.
    }
  }

  private async run(): Promise<void> {
    if (this.state.kind === 'busy') return;
    try {
      let release = this.state.kind === 'available' ? this.state.release : null;
      if (!release) {
        this.set({ kind: 'busy', key: 'update.checking' });
        release = await findUpdate();
      }
      if (!release) {
        this.flash('update.latest');
        return;
      }
      this.set({ kind: 'busy', key: 'update.downloading', percent: 0 });
      const result = await installUpdate(release, (percent) => {
        if (this.state.kind === 'busy')
          this.set({ kind: 'busy', key: 'update.downloading', percent: Math.max(0, percent) });
      });
      if (result === 'permission') {
        this.set({ kind: 'available', release });
        this.flash('update.permission', { kind: 'available', release });
      } else {
        this.set({ kind: 'available', release });
      }
    } catch {
      this.flash('update.failed');
    }
  }

  private flash(key: StringKey, after: State = { kind: 'idle' }): void {
    this.set({ kind: 'message', key });
    window.clearTimeout(this.messageTimer);
    this.messageTimer = window.setTimeout(() => {
      this.set(after);
    }, UPDATES.messageMs);
  }

  private set(state: State): void {
    this.state = state;
    this.render();
  }

  private render(): void {
    const s = this.state;
    const label =
      s.kind === 'idle'
        ? t('update.button')
        : s.kind === 'available'
          ? t('update.available', { build: s.release.build })
          : s.kind === 'busy'
            ? t(s.key, { percent: s.percent ?? 0 })
            : t(s.key);
    this.element.textContent = label;
    this.element.dataset.state = s.kind;
    this.element.setAttribute('aria-busy', String(s.kind === 'busy'));
  }
}
