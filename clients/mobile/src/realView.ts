// Pure helpers for the «Real world» tab (M2b, ADR-0015): quote scale and currency, the chosen symbol, recent base-rate
// decisions, the paper-position price and P&L look, and the quantity check before opening.
// Kept free of runtime imports and non-erasable TS so `node --test` can load this file directly; the text → minor
// units parsing (`parseToMinor` in `money.ts`) stays there, and the screen passes its result in.

type Quote = { symbol: string; scale?: number; quoteCurrency?: string };

/** Price scale of a symbol's quote; 2 when the symbol has no quote. */
export function scaleOf(quotes: readonly Quote[], symbol: string): number {
  return quotes.find((q) => q.symbol === symbol)?.scale ?? 2;
}

/** Quote currency of a symbol; '' when the symbol has no quote. */
export function currencyOf(quotes: readonly Quote[], symbol: string): string {
  return quotes.find((q) => q.symbol === symbol)?.quoteCurrency ?? '';
}

/** The symbol the open form works with: the picked one, else the first quote's, else null. */
export function chosenSymbol(picked: string | null, quotes: readonly Quote[]): string | null {
  return picked ?? quotes[0]?.symbol ?? null;
}

/** The last six base-rate decisions, newest first; the input is not changed. */
export function recentDecisions<D extends { date: number }>(history: readonly D[]): D[] {
  return history
    .slice()
    .sort((a, b) => b.date - a.date)
    .slice(0, 6);
}

/** Price shown for a paper position: the exit price when there is one, else the current price. */
export function paperShownPrice(p: { exitPrice?: number | null; currentPrice: number }): number {
  return p.exitPrice ?? p.currentPrice;
}

/** Sign prefix for a P&L: '+' above zero, '' otherwise (the formatted money already carries the minus). */
export function pnlPrefix(pnl: number): string {
  return pnl > 0 ? '+' : '';
}

/** Colour tone of a P&L: zero counts as positive, as the screen has always shown it. */
export function pnlTone(pnl: number): 'positive' | 'negative' {
  return pnl >= 0 ? 'positive' : 'negative';
}

/**
 * Body of the open-paper request, or null when the quantity did not parse. `qtyMinor` is `parseToMinor(qty, 0)`
 * from `money.ts`, computed by the screen.
 */
export function paperOpenRequest<S extends string>(
  symbol: string,
  side: S,
  qtyMinor: number | null,
): { symbol: string; side: S; qty: number } | null {
  return qtyMinor === null ? null : { symbol, side, qty: qtyMinor };
}
