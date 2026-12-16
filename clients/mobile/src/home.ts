// Pure helpers for the home screen (src/app/home.tsx): which balance row is which, the cash total, whether the
// «in orders» line shows, and the piece counts with their fallbacks. Integers only (minor units).
// Kept free of runtime imports and non-erasable TS so `node --test` can load this file directly.

/** The fields of a balance these helpers read (a subset of Schemas['Balance']). */
export type BalanceLike = { asset: string; available: number; reserved: number };

/** The balance of one asset, or undefined while `me` is not loaded or the account has none. */
export function findBalance<B extends BalanceLike>(balances: readonly B[] | undefined, asset: string): B | undefined {
  return balances?.find((b) => b.asset === asset);
}

/** What the account holds in an asset: spendable plus held by open orders. */
export function cashTotal(b: BalanceLike): number {
  return b.available + b.reserved;
}

/** The «in orders» line shows only when open orders hold something. */
export function showsInOrders(b: BalanceLike | undefined): boolean {
  return b !== undefined && b.reserved > 0;
}

/** AMBER pieces on the FX account; no balance counts as 0. */
export function amberPieces(balances: readonly BalanceLike[] | undefined): number {
  return findBalance(balances, 'AMBER')?.available ?? 0;
}

/** SILK pieces on the broker account; no balance shows as a dash. */
export function silkPieces(balances: readonly BalanceLike[] | undefined): number | '—' {
  return findBalance(balances, 'SILK')?.available ?? '—';
}
