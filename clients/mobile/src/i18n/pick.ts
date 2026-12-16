// ADR-0014: the device language is the first guess, the user's stored choice wins, ru is the fallback.
// Pure functions, no imports, so `node --test` loads this file directly.

export type Lang = 'ru' | 'en';

/** The device's language code as a first guess: only `en` maps to English; anything else (kk, ru, unknown) is ru. */
export function deviceGuess(languageCode: string | null | undefined): Lang {
  return languageCode === 'en' ? 'en' : 'ru';
}

/** The language to show: the user's stored choice wins over the device guess. */
export function effectiveLang(stored: Lang | null | undefined, device: Lang): Lang {
  return stored ?? device;
}

/** The value the language switch shows for i18next's current language. Exact match only: `en-GB` shows ru. */
export function switchValue(i18nLanguage: string | null | undefined): Lang {
  return i18nLanguage === 'en' ? 'en' : 'ru';
}
