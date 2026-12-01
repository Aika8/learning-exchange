import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import ru from './ru.json';
import en from './en.json';

export type Language = 'ru' | 'en';

/**
 * ADR-0014: the language the client starts in. A saved choice wins; otherwise en only for a device language that
 * starts with «en», and ru (the fallback) for everything else — «kk», «de», empty — as the mobile app does.
 */
export function initialLanguage(saved: string | null, navigatorLanguage: string | undefined): Language {
  if (saved === 'en' || saved === 'ru') return saved;
  return (navigatorLanguage ?? '').toLowerCase().startsWith('en') ? 'en' : 'ru';
}

// ADR-0014: keys only in UI code; ru is the fallback; the choice is remembered; switching re-renders (Observer).
const saved = localStorage.getItem('lang');
void i18n.use(initReactI18next).init({
  resources: { ru: { translation: ru }, en: { translation: en } },
  lng: initialLanguage(saved, navigator.language),
  fallbackLng: 'ru',
  interpolation: { escapeValue: false },
});
i18n.on('languageChanged', (lng) => {
  localStorage.setItem('lang', lng);
  document.documentElement.lang = lng;
});

export default i18n;
