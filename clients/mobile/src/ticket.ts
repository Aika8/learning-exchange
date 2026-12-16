// Pure helpers for the order ticket (design S04): best price, preview, journal note and field checks.
// Kept free of imports and non-erasable TS so `node --test` can load this file directly; helpers that live in other
// modules (fee, text → minor units) come in as parameters, and the screen passes them in.

export type TicketSide = 'BUY' | 'SELL';
export type TicketType = 'LIMIT' | 'MARKET';
type Level = { price: number };

/** Best price the order would meet: the best ask for a BUY, the best bid for a SELL; null without a book or a level. */
export function bestFor(side: TicketSide, book: { bids: Level[]; asks: Level[] } | null | undefined): number | null {
  const level = side === 'BUY' ? book?.asks[0] : book?.bids[0];
  return level?.price ?? null;
}

/** Price used for the preview: the typed limit price, or the best price for a market order (null if none). */
export function previewPrice(type: TicketType, priceMinor: number | null, best: number | null): number | null {
  return type === 'LIMIT' ? priceMinor : best ?? null;
}

/**
 * Notional (price × qty) and its fee, both minor units of the quote; null while the price or quantity is missing or zero.
 * `feeOf` is the fee rule from `finance.ts`.
 */
export function ticketPreview(
  priceMinor: number | null,
  qtyMinor: number | null,
  feeBps: number,
  feeOf: (notional: number, feeBps: number) => number,
): { notional: number; fee: number } | null {
  if (!priceMinor || !qtyMinor) return null;
  const notional = priceMinor * qtyMinor;
  return { notional, fee: feeOf(notional, feeBps) };
}

/**
 * Trade-journal note sent with the order, or null when nothing is filled in. The why is trimmed (empty → null);
 * a planned risk that is not positive is not sent (null).
 */
export function journalNote<S extends string, M extends string>(
  why: string,
  marketState: S | null,
  mood: M | null,
  riskMinor: number | null,
): { why: string | null; marketState: S | null; mood: M | null; plannedRisk: number | null } | null {
  const w = why.trim();
  if (!(w || marketState || mood || riskMinor)) return null;
  return { why: w || null, marketState, mood, plannedRisk: riskMinor && riskMinor > 0 ? riskMinor : null };
}

/**
 * Field errors as i18n message keys: a LIMIT order needs a price, every order a quantity. `parse` is `parseToMinor`
 * from `money.ts`. An empty list means the fields are valid.
 */
export function ticketErrors(
  type: TicketType,
  priceText: string,
  qtyText: string,
  scales: { priceScale: number; qtyScale: number },
  parse: (text: string, scale: number) => number | null,
): { path: 'price' | 'qty'; message: 'ticket.errPrice' | 'ticket.errQty' }[] {
  const errors: { path: 'price' | 'qty'; message: 'ticket.errPrice' | 'ticket.errQty' }[] = [];
  if (type === 'LIMIT' && parse(priceText, scales.priceScale) === null) errors.push({ path: 'price', message: 'ticket.errPrice' });
  if (parse(qtyText, scales.qtyScale) === null) errors.push({ path: 'qty', message: 'ticket.errQty' });
  return errors;
}
