// Pure helpers for the instrument screen (src/app/instrument.tsx): my open orders of the shown instrument,
// whether Buy/Sell are disabled, which detail card a kind links to, the arrow and colour token of an order row,
// and the slice of the trades tape. Colours are returned as theme token names, not values.
// Kept free of runtime imports and non-erasable TS so `node --test` can load this file directly.

export type Side = 'BUY' | 'SELL';
export type Kind = 'STOCK' | 'FX' | 'BOND' | 'FUND';

/** How many trades the tape shows. */
export const TAPE_SIZE = 8;

/** My open orders of this instrument only; other instruments' orders are dropped, order kept. */
export function ordersOf<O extends { instrument: string }>(orders: readonly O[] | null | undefined, instrumentId: string): O[] {
  return (orders ?? []).filter((o) => o.instrument === instrumentId);
}

/**
 * Buy/Sell are disabled only when the instrument is known to be halted (`tradingOpen === false`).
 * An instrument missing from the list (still loading, unknown) keeps them enabled.
 */
export function tradingDisabled(live: { tradingOpen: boolean } | null | undefined): boolean {
  return live?.tradingOpen === false;
}

/** The detail card a kind opens: route, test id and the i18n key of the link text. */
export type DetailLink = { pathname: '/company' | '/funds' | '/bonds'; testID: string; labelKey: string };

/** STOCK → company card, FUND → funds, BOND → bonds; FX (and anything else) has no card. */
export function detailLink(kind: string): DetailLink | null {
  switch (kind) {
    case 'STOCK':
      return { pathname: '/company', testID: 'open-company', labelKey: 'instrument.companyCard' };
    case 'FUND':
      return { pathname: '/funds', testID: 'open-fund', labelKey: 'instrument.fundCard' };
    case 'BOND':
      return { pathname: '/bonds', testID: 'open-bond', labelKey: 'instrument.bondCard' };
    default:
      return null;
  }
}

/** Arrow and theme colour token of an order row: ▲/bid for a buy, ▼/ask for a sell. */
export function sideMark(side: Side): { arrow: '▲' | '▼'; tone: 'bid' | 'ask' } {
  return side === 'BUY' ? { arrow: '▲', tone: 'bid' } : { arrow: '▼', tone: 'ask' };
}

/** The first TAPE_SIZE trades (the feed is newest first). */
export function tapeSlice<T>(trades: readonly T[] | null | undefined): T[] {
  return (trades ?? []).slice(0, TAPE_SIZE);
}
