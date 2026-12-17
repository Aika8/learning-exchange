// The real-world panel's (components/RealWorldPanel.tsx) choices as pure functions. No runtime imports:
// api/client.ts reads sessionStorage at import.
import type { PaperPosition, RealWorld } from './api/client';

type Quotes = Pick<RealWorld, 'quotes'> | null | undefined;
type Decision = { date: number; rateBps: number };

/** Price scale a symbol is quoted in; 2 for a symbol the feed does not list. */
export const DEFAULT_REAL_SCALE = 2;

export function realScaleOf(rw: Quotes, symbol: string): number {
  return rw?.quotes.find((q) => q.symbol === symbol)?.scale ?? DEFAULT_REAL_SCALE;
}

/** Quote currency of a symbol; '' for a symbol the feed does not list. */
export function realQuoteCurrencyOf(rw: Quotes, symbol: string): string {
  return rw?.quotes.find((q) => q.symbol === symbol)?.quoteCurrency ?? '';
}

/** The symbol the paper form uses: the one chosen, else the first quote, else ''. */
export function chosenSymbol(chosen: string, rw: Quotes): string {
  return chosen || rw?.quotes[0]?.symbol || '';
}

/** Rate decisions newest first, whatever order they come in. The input is not changed. */
export function decisionsNewestFirst<D extends Decision>(history: readonly D[]): D[] {
  return history.slice().sort((a, b) => b.date - a.date);
}

/** Price shown for a paper position: the current price while open, the exit price once closed (current if none). */
export function paperShownPrice(p: Pick<PaperPosition, 'open' | 'currentPrice' | 'exitPrice'>): number {
  return p.open ? p.currentPrice : (p.exitPrice ?? p.currentPrice);
}
