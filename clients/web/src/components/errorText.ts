import { useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { errorKey } from '../api/client';
import ru from '../i18n/ru.json';

/** The error codes that have a message of their own (ru is the fallback language, so it lists them all). */
const KNOWN: readonly string[] = Object.keys(ru.errors);

/**
 * The translated message for any failure: a known refusal shows its own text, an unknown code the generic
 * BAD_REQUEST one, anything that is not an ApiError NETWORK. The one place panels turn an error into text.
 */
export function useErrorText(): (e: unknown) => string {
  const { t } = useTranslation();
  return useCallback((e: unknown) => t(errorKey(e, KNOWN)), [t]);
}
