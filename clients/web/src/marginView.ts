// The margin panel's (components/Margin.tsx) choices as pure functions. Collateral stays collateralPreview in
// m2a.ts. No runtime imports: api/client.ts reads sessionStorage at import.
import type { BookSnapshot, MarginPosition } from './api/client';

type Book = Pick<BookSnapshot, 'bids' | 'asks' | 'lastPrice'>;

/**
 * The price a new margin position would open near: the best ask for BUY, the best bid for SELL; with that side
 * empty, the last trade price; with neither (or no book), null.
 */
export function marginReferencePrice(book: Book | null | undefined, side: 'BUY' | 'SELL'): number | null {
  const best = side === 'BUY' ? book?.asks[0]?.price : book?.bids[0]?.price;
  return best ?? book?.lastPrice ?? null;
}

/** The positions on this instrument, in the order the server sent them. */
export function positionsOf<P extends Pick<MarginPosition, 'instrument'>>(
  positions: readonly P[] | null | undefined,
  instrument: string,
): P[] {
  return (positions ?? []).filter((p) => p.instrument === instrument);
}
