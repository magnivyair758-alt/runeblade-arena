/**
 * Localization (SPEC §13.4). Every player-facing string comes from locales/<lang>.json.
 * Switching language applies instantly: listeners re-render their text, no reload.
 */

import type { LanguageCode } from '../config/game.config';
import { GAME_CONFIG } from '../config/game.config';
import en from './locales/en.json';
import he from './locales/he.json';

export type StringKey = keyof typeof en;

/** The Hebrew table must have exactly the English keys; the type check and a test enforce it. */
const TABLES: Readonly<Record<LanguageCode, Readonly<Record<StringKey, string>>>> = { en, he };

const RTL_LANGUAGES: ReadonlySet<LanguageCode> = new Set<LanguageCode>(['he']);

let current: LanguageCode = 'en';
const listeners = new Set<(lang: LanguageCode) => void>();

export function isLanguage(value: unknown): value is LanguageCode {
  return typeof value === 'string' && (GAME_CONFIG.languages as readonly string[]).includes(value);
}

export function isRtl(lang: LanguageCode): boolean {
  return RTL_LANGUAGES.has(lang);
}

export function currentLanguage(): LanguageCode {
  return current;
}

/** The string for `key` in the current language, with {name} placeholders filled from `params`. */
export function t(key: StringKey, params?: Readonly<Record<string, string | number>>): string {
  const text = TABLES[current][key];
  if (!params) return text;
  return text.replace(/\{(\w+)\}/g, (match, name: string) =>
    name in params ? String(params[name]) : match,
  );
}

/** The table of a language, for tests and tools. */
export function stringTable(lang: LanguageCode): Readonly<Record<StringKey, string>> {
  return TABLES[lang];
}

/**
 * Picks the starting language: an explicit choice (?lang= or #he / #en), then the saved setting,
 * then the browser's preferred languages, then English.
 */
export function detectLanguage(options: {
  readonly search: string;
  readonly hash: string;
  readonly saved: string | null;
  readonly browser: readonly string[];
}): LanguageCode {
  const fromQuery = new URLSearchParams(options.search).get('lang');
  if (isLanguage(fromQuery)) return fromQuery;
  const fromHash = options.hash.replace(/^#/, '');
  if (isLanguage(fromHash)) return fromHash;
  if (isLanguage(options.saved)) return options.saved;
  for (const tag of options.browser) {
    const base = tag.toLowerCase().split('-')[0];
    if (base === 'iw') return 'he';
    if (isLanguage(base)) return base;
  }
  return 'en';
}

/** Applies a language to the document (lang, dir, title) and notifies listeners. */
export function setLanguage(lang: LanguageCode): void {
  current = lang;
  if (typeof document !== 'undefined') {
    const root = document.documentElement;
    root.lang = lang;
    root.dir = isRtl(lang) ? 'rtl' : 'ltr';
    document.title = t('game.title');
  }
  for (const listener of listeners) listener(lang);
}

/** Subscribes to language changes; returns an unsubscribe function. */
export function onLanguageChange(listener: (lang: LanguageCode) => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}
