// LE-274: the real-world panel's symbol facts, decisions order and paper price, outside the component.
import { describe, expect, it } from 'vitest';
import {
  DEFAULT_REAL_SCALE,
  chosenSymbol,
  decisionsNewestFirst,
  paperShownPrice,
  realQuoteCurrencyOf,
  realScaleOf,
} from './realView';

const quote = (symbol: string, scale: number, quoteCurrency: string) =>
  ({ symbol, scale, quoteCurrency, price: 1, asOf: 0, source: { id: 's', name: 's' } }) as never;
const rw = { quotes: [quote('AAA', 4, 'USD'), quote('BBB', 0, 'KZT')] };

describe('scale and currency of a symbol', () => {
  it('reads the quote of a known symbol', () => {
    expect(realScaleOf(rw, 'AAA')).toBe(4);
    expect(realScaleOf(rw, 'BBB')).toBe(0);
    expect(realQuoteCurrencyOf(rw, 'BBB')).toBe('KZT');
  });

  it('falls back for an unknown symbol or no data', () => {
    expect(realScaleOf(rw, 'ZZZ')).toBe(DEFAULT_REAL_SCALE);
    expect(DEFAULT_REAL_SCALE).toBe(2);
    expect(realQuoteCurrencyOf(rw, 'ZZZ')).toBe('');
    expect(realScaleOf(undefined, 'AAA')).toBe(2);
    expect(realQuoteCurrencyOf(null, 'AAA')).toBe('');
  });
});

describe('chosenSymbol', () => {
  it('keeps the chosen one, else the first quote, else empty', () => {
    expect(chosenSymbol('BBB', rw)).toBe('BBB');
    expect(chosenSymbol('', rw)).toBe('AAA');
    expect(chosenSymbol('', { quotes: [] })).toBe('');
    expect(chosenSymbol('', undefined)).toBe('');
  });
});

describe('decisionsNewestFirst', () => {
  it('sorts decisions given in random order, newest first, without changing the input', () => {
    const history = [
      { date: 300, rateBps: 1450 },
      { date: 100, rateBps: 1525 },
      { date: 400, rateBps: 1425 },
      { date: 200, rateBps: 1500 },
    ];
    const copy = history.map((d) => ({ ...d }));
    expect(decisionsNewestFirst(history).map((d) => d.date)).toEqual([400, 300, 200, 100]);
    expect(history).toEqual(copy);
  });

  it('gives the same as the old reverse for oldest-first input', () => {
    const asc = [{ date: 1, rateBps: 1 }, { date: 2, rateBps: 2 }, { date: 3, rateBps: 3 }];
    expect(decisionsNewestFirst(asc)).toEqual(asc.slice().reverse());
    expect(decisionsNewestFirst([])).toEqual([]);
  });
});

describe('paperShownPrice', () => {
  it('shows the current price while open, even with an exit price', () => {
    expect(paperShownPrice({ open: true, currentPrice: 120, exitPrice: 99 })).toBe(120);
  });

  it('shows the exit price once closed', () => {
    expect(paperShownPrice({ open: false, currentPrice: 120, exitPrice: 99 })).toBe(99);
  });

  it('shows the current price for a closed position without an exit price', () => {
    expect(paperShownPrice({ open: false, currentPrice: 120, exitPrice: null })).toBe(120);
    expect(paperShownPrice({ open: false, currentPrice: 120 })).toBe(120);
  });
});
