// Pure helpers for the web order form: reference price, notional, fee and validity of the preview.
// No React and no runtime import of `./api/client` (it reads sessionStorage at import); books are structural types.
// The fee rule and the best-price rule equal mobile's (`clients/mobile/src/finance.ts`, `ticket.ts`) — the clients
// stay independent at runtime, and `orderForm.test.ts` checks they agree.
import { parseToMinor } from './money';

export type OrderSide = 'BUY' | 'SELL';
export type OrderType = 'LIMIT' | 'MARKET';
type Level = { price: number };
type Book = { bids: Level[]; asks: Level[] };

/** Fee on a notional: floor(notional × feeBps / 10 000), in the notional's minor units. 999 × 5 bps → 0. */
export function feeOf(notional: number, feeBps: number): number {
  return Math.floor((notional * feeBps) / 10_000);
}

/** Best price the order would meet: the best ask for a BUY, the best bid for a SELL; null without a book or a level. */
export function bestFor(side: OrderSide, book: Book | null | undefined): number | null {
  const level = side === 'BUY' ? book?.asks[0] : book?.bids[0];
  return level?.price ?? null;
}

export type OrderPreview = {
  /** Price typed as minor units (LIMIT only), null when missing or not a number at this scale. */
  priceMinor: number | null;
  /** Quantity in minor units of the base, null when missing or not a number at this scale. */
  qtyUnits: number | null;
  /** Limit price, or for a market order the best price on the other side; null when there is none. */
  refPrice: number | null;
  /** refPrice × qty and its fee, minor units of the quote; null while either is missing. */
  notional: number | null;
  fee: number | null;
  /** The order can be sent: a quantity, and a price for a limit order. */
  valid: boolean;
};

/** Everything the form shows and checks before sending, from the typed text and the book. */
export function orderPreview(input: {
  side: OrderSide;
  type: OrderType;
  price: string;
  qty: string;
  priceScale: number;
  qtyScale: number;
  feeBps: number;
  book: Book | null | undefined;
}): OrderPreview {
  const priceMinor = input.type === 'LIMIT' ? parseToMinor(input.price, input.priceScale) : null;
  const qtyUnits = parseToMinor(input.qty, input.qtyScale);
  const refPrice = input.type === 'LIMIT' ? priceMinor : bestFor(input.side, input.book);
  const notional = refPrice && qtyUnits ? refPrice * qtyUnits : null;
  const fee = notional ? feeOf(notional, input.feeBps) : null;
  const valid = qtyUnits !== null && (input.type === 'MARKET' || priceMinor !== null);
  return { priceMinor, qtyUnits, refPrice, notional, fee, valid };
}
