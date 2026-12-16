import type { atrPositionSize, positionSize, stopFromDistance } from './finance';

export type SizeMode = 'PRICE' | 'ATR';
export type SizeSide = 'BUY' | 'SELL';

/** The finance helpers the calculation is built on; the screen passes the ones from `finance.ts` (one formula, one place). */
export type SizeMath = {
  positionSize: typeof positionSize;
  atrPositionSize: typeof atrPositionSize;
  stopFromDistance: typeof stopFromDistance;
};

/** Parsed inputs in minor units. `stop` is the typed stop price (0 when empty); `atr` is null until ATR is ready. */
export type SizeInputs = {
  capital: number;
  riskBps: number;
  entry: number;
  stop: number;
  atr: number | null;
  kX100: number;
  side: SizeSide;
};

export type SizeResult = { qty: number; riskBudget: number; atRisk: number; distance: number };

/** What the position-size helper shows: the sizing, the protective stop price and its side, and the risk money to journal. */
export type SizeView = { result: SizeResult | null; stop: number | null; side: SizeSide; riskMoney: number | null };

/**
 * PRICE: the stop is typed; the protective stop's side follows from where it sits (below the entry → SELL).
 * ATR: the stop is k × ATR away from the entry on the side of the trade; a long is protected by a SELL stop.
 * ATR not ready → no result, and the side stays the chosen one.
 */
export function sizeFor(mode: SizeMode, inputs: SizeInputs, math: SizeMath): SizeView {
  const { capital, riskBps, entry, stop, atr, kX100, side } = inputs;
  let result: SizeResult | null = null;
  let stopAt: number | null = null;
  let useSide: SizeSide = side;
  if (mode === 'PRICE') {
    const p = math.positionSize(capital, riskBps, entry, stop);
    result = p && { ...p, distance: Math.abs(entry - stop) };
    stopAt = stop || null;
    useSide = stop < entry ? 'SELL' : 'BUY';
  } else if (atr != null) {
    result = math.atrPositionSize(capital, riskBps, atr, kX100);
    stopAt = result ? math.stopFromDistance(entry, result.distance, side) : null;
    // The protective stop closes the position: a long is protected by a SELL stop.
    useSide = side === 'BUY' ? 'SELL' : 'BUY';
  }
  const riskMoney = result && result.riskBudget > 0 ? result.riskBudget : null;
  return { result, stop: stopAt, side: useSide, riskMoney };
}
