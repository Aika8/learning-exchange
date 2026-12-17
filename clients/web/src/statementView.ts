// The statement panel's pure parts (src/components/StatementPanel.tsx): the period range and the price/qty cell.
// No runtime imports: vitest runs without a DOM, and src/api/client.ts reads sessionStorage at import.
import type { Statement } from './api/client';

type StatementLine = Statement['lines'][number];

/** Each period's span in milliseconds; `all` has none (the whole history). */
export const PERIODS = { all: null, hour: 3_600_000, day: 86_400_000 } as const;
export type Period = keyof typeof PERIODS;

/**
 * The `from` of the statement query: `anchor − span`. No `from` (the whole history) for `all`, and none while there
 * is no anchor yet (the clock has not arrived when the period was chosen).
 */
export function rangeFor(period: Period, anchor: number | undefined): number | undefined {
  const span = PERIODS[period];
  return span !== null && anchor !== undefined ? anchor - span : undefined;
}

/** The price/qty cell of a statement line, as parts the component formats. */
export type LineAmount =
  | { kind: 'priced'; price: number; qty: number | null | undefined }
  | { kind: 'qty'; qty: number }
  | { kind: 'none' };

/** A price is shown as price × qty; without one, the qty alone; with neither, a dash. */
export function lineAmount(line: Pick<StatementLine, 'price' | 'qty'>): LineAmount {
  if (line.price != null) return { kind: 'priced', price: line.price, qty: line.qty };
  if (line.qty != null) return { kind: 'qty', qty: line.qty };
  return { kind: 'none' };
}
