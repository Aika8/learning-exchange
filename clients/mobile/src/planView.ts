// Pure helpers for the plan screen (src/app/plan.tsx): the portfolio value per asset, the actual share of each asset,
// the parsing of the target field and the date of the next check. Integers only: minor units, basis points.
// Kept free of runtime imports and non-erasable TS so `node --test` can load this file directly; constants from other
// modules (HALF_YEAR_DAYS from src/m4.ts) come in as parameters.

/** The fields of a balance these helpers read (a subset of Schemas['Balance']). */
export type BalanceLike = { asset: string; available: number; reserved: number };
/** The fields of an instrument these helpers read (a subset of Schemas['Instrument']). */
export type PricedInstrument = { id: string; qtyScale: number };

/**
 * Portfolio value per asset in SPARK minor units: SPARK cash (available + reserved) plus, for each priced instrument
 * `<ASSET>-SPARK`, the holding × its last price / 10^qtyScale, floored. `lastPrices[n]` belongs to `priced[n]`; a
 * holding whose price is not known yet (null/undefined) is skipped, as is a zero holding.
 */
export function portfolioValues(
  balances: readonly BalanceLike[] | undefined,
  priced: readonly PricedInstrument[],
  lastPrices: readonly (number | null | undefined)[],
): Record<string, number> {
  const out: Record<string, number> = {};
  const all = balances ?? [];
  const cash = all.find((b) => b.asset === 'SPARK');
  if (cash) out.SPARK = cash.available + cash.reserved;
  const held = all.filter((b) => b.asset !== 'SPARK' && b.available + b.reserved > 0);
  priced.forEach((i, n) => {
    const last = lastPrices[n];
    const b = held.find((x) => `${x.asset}-SPARK` === i.id);
    if (last != null && b) out[b.asset] = Math.floor(((b.available + b.reserved) * last) / 10 ** i.qtyScale);
  });
  return out;
}

/** The share of `value` in `total`, in basis points (rounded); 0 when the total is 0. */
export function shareBps(value: number, total: number): number {
  return total > 0 ? Math.round((value * 10_000) / total) : 0;
}

/** The target field: a whole percent 0–100 (a comma counts as the decimal point, the fraction is dropped) → bps. */
export function parseTargetPercent(text: string): number {
  return Math.max(0, Math.min(100, Math.floor(Number(text.replace(',', '.')) || 0))) * 100;
}

/** When the next rebalancing check is due: half a year of bank days after the last one; null before the first. */
export function nextCheckAt(lastCheck: number | null, dayMillis: number, halfYearDays: number): number | null {
  return lastCheck == null ? null : lastCheck + halfYearDays * dayMillis;
}
