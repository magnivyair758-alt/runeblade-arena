import { describe, expect, it } from 'vitest';
import { GAME_CONFIG } from '../../src/config/game.config';
import { detectLanguage, isRtl, setLanguage, stringTable, t } from '../../src/ui/i18n';

describe('localization', () => {
  it('has the same keys in every language, none empty', () => {
    const english = Object.keys(stringTable('en')).sort();
    for (const lang of GAME_CONFIG.languages) {
      const table = stringTable(lang);
      expect(Object.keys(table).sort()).toEqual(english);
      for (const value of Object.values(table)) expect(value.trim().length).toBeGreaterThan(0);
    }
  });

  it('really translates Hebrew strings that contain words', () => {
    const en = stringTable('en');
    const he = stringTable('he');
    const hebrewLetters = /[֐-׿]/;
    for (const key of Object.keys(en) as (keyof typeof en)[]) {
      if (/[a-z]{3}/i.test(en[key]) && key !== 'lang.other') {
        expect(he[key], key).toMatch(hebrewLetters);
      }
    }
  });

  it('marks Hebrew as right-to-left', () => {
    expect(isRtl('he')).toBe(true);
    expect(isRtl('en')).toBe(false);
  });

  it('switches language instantly and fills placeholders', () => {
    setLanguage('he');
    expect(t('hint.move')).toBe('תזוזה');
    setLanguage('en');
    expect(t('hint.move')).toBe('Move');
    expect(t('game.title', { unused: 1 })).toBe('Runeblade Arena');
  });

  it('detects the language from the URL, the saved setting, then the browser', () => {
    const base = { search: '', hash: '', saved: null, browser: ['en-US'] };
    expect(detectLanguage(base)).toBe('en');
    expect(detectLanguage({ ...base, browser: ['he-IL', 'en'] })).toBe('he');
    expect(detectLanguage({ ...base, browser: ['iw'] })).toBe('he');
    expect(detectLanguage({ ...base, saved: 'he' })).toBe('he');
    expect(detectLanguage({ ...base, saved: 'he', search: '?lang=en' })).toBe('en');
    expect(detectLanguage({ ...base, hash: '#he' })).toBe('he');
    expect(detectLanguage({ ...base, browser: ['fr-FR'] })).toBe('en');
  });
});
