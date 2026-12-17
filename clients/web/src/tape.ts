// The live trades tape behind useMarket (src/hooks.ts), as a pure function. The rule is the same as mobile's
// mergeTrades (clients/mobile/src/market.ts); the cap is each client's own choice. No runtime imports.
import type { Trade } from './api/client';

/** How many trades the web tape keeps (mobile keeps 20). */
export const TRADES_CAP = 40;

/**
 * The trades tape, newest first: the incoming batch (oldest first, as the socket sends it) is reversed and put on
 * top of what was shown, then the tape is cut to `cap`. Neither input is changed.
 */
export function mergeTrades<T = Trade>(prev: readonly T[], incoming: readonly T[], cap: number = TRADES_CAP): T[] {
  return [...incoming.slice().reverse(), ...prev].slice(0, cap);
}
