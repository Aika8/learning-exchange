// Pure helpers behind the market hooks (src/hooks.ts): display names, the account refetch keys and the trades tape.
// Kept free of runtime imports and non-erasable TS so `node --test` can load this file directly.
import type { Schemas, Trade } from './api/client';

/** The real-name pair of a catalogue item; only what displayName reads. */
type CatalogueEntry = Pick<Schemas['CatalogueItem'], 'instrument' | 'real'>;

/**
 * Display name of an instrument in the given language: ru* → the Russian real name, anything else → English.
 * Catalogue not loaded yet (undefined) or an id it does not know → the id itself.
 */
export function displayName(catalogue: readonly CatalogueEntry[] | undefined, id: string, lang: string): string {
  const item = catalogue?.find((i) => i.instrument === id);
  if (!item) return id;
  return lang.startsWith('ru') ? item.real.ru : item.real.en;
}

/** Query keys an account nudge (ORDER, TRADE, DEPOSIT, CONDITIONAL, MARGIN, SAVINGS) invalidates. */
export const ACCOUNT_KEYS: readonly string[] = ['me', 'orders', 'conditional', 'savings', 'statement', 'achievements'];

/** How many trades the live tape keeps. */
export const TRADES_CAP = 20;

/**
 * The trades tape, newest first: the incoming batch (oldest first, as the socket sends it) is reversed and put on
 * top of what was shown, then the tape is cut to `cap`. Neither input is changed.
 */
export function mergeTrades<T = Trade>(prev: readonly T[], incoming: readonly T[], cap: number = TRADES_CAP): T[] {
  return [...incoming.slice().reverse(), ...prev].slice(0, cap);
}
