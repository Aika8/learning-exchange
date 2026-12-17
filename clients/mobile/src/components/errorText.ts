import { useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey } from '../api/result';
import ru from '../i18n/ru.json';

/** The error codes the catalogue has a message for: the keys of `errors` in ru.json (the fallback language). */
const KNOWN: ReadonlySet<string> = new Set(Object.keys(ru.errors));

/**
 * One way for every screen to show an error from a query or a mutation: a known server code gets its own message,
 * an unknown code «Неверный запрос», anything that is not an ApiError «Сервер недоступен» (see errorKey).
 */
export function useErrorText(): (e: unknown) => string {
  const { t } = useTranslation();
  return useCallback((e: unknown) => t(errorKey(e, KNOWN)), [t]);
}
