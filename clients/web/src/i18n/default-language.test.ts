import { beforeAll, describe, expect, it, vi } from 'vitest';

// i18n.ts initialises i18next on import and reads browser globals; give it harmless ones (tests run in node).
let initialLanguage: (saved: string | null, navigatorLanguage: string | undefined) => string;

beforeAll(async () => {
  vi.stubGlobal('localStorage', { getItem: () => null, setItem: () => {} });
  vi.stubGlobal('navigator', { language: 'kk' });
  vi.stubGlobal('document', { documentElement: { lang: '' } });
  ({ initialLanguage } = await import('./i18n'));
});

describe('initialLanguage (ADR-0014: ru is the fallback)', () => {
  it('starts in ru for a device language that is neither ru nor en', () => {
    expect(initialLanguage(null, 'kk')).toBe('ru');
    expect(initialLanguage(null, 'kk-KZ')).toBe('ru');
    expect(initialLanguage(null, 'de')).toBe('ru');
    expect(initialLanguage(null, '')).toBe('ru');
    expect(initialLanguage(null, undefined)).toBe('ru');
  });

  it('starts in ru for a Russian device', () => {
    expect(initialLanguage(null, 'ru-RU')).toBe('ru');
  });

  it('starts in en only for an English device', () => {
    expect(initialLanguage(null, 'en')).toBe('en');
    expect(initialLanguage(null, 'en-GB')).toBe('en');
    expect(initialLanguage(null, 'EN-us')).toBe('en');
  });

  it('a saved choice wins over the device language', () => {
    expect(initialLanguage('en', 'kk')).toBe('en');
    expect(initialLanguage('ru', 'en-GB')).toBe('ru');
  });

  it('ignores a saved value that is not a known language', () => {
    expect(initialLanguage('fr', 'en-GB')).toBe('en');
    expect(initialLanguage('fr', 'de')).toBe('ru');
  });
});
