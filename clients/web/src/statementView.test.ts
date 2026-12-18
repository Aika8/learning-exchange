// LE-275: the statement panel's period range and price/qty cell, as pure functions.
import { describe, expect, it } from 'vitest';
import { PERIODS, lineAmount, rangeFor } from './statementView';

describe('rangeFor', () => {
  const anchor = 1_800_000_000_000;

  it('starts an hour before the anchor for the hour period', () => {
    expect(rangeFor('hour', anchor)).toBe(anchor - 3_600_000);
  });

  it('starts a day before the anchor for the day period', () => {
    expect(rangeFor('day', anchor)).toBe(anchor - 86_400_000);
  });

  it('has no from for the all period, with or without an anchor', () => {
    expect(rangeFor('all', anchor)).toBeUndefined();
    expect(rangeFor('all', undefined)).toBeUndefined();
  });

  it('has no from while there is no anchor yet', () => {
    expect(rangeFor('hour', undefined)).toBeUndefined();
    expect(rangeFor('day', undefined)).toBeUndefined();
  });

  it('offers the periods all, hour, day in that order', () => {
    expect(Object.keys(PERIODS)).toEqual(['all', 'hour', 'day']);
  });
});

describe('lineAmount', () => {
  it('gives price and qty for a line with a price', () => {
    expect(lineAmount({ price: 10_250, qty: 3 })).toEqual({ kind: 'priced', price: 10_250, qty: 3 });
  });

  it('gives the qty alone for a line without a price', () => {
    expect(lineAmount({ price: null, qty: 5 })).toEqual({ kind: 'qty', qty: 5 });
    expect(lineAmount({ qty: 0 })).toEqual({ kind: 'qty', qty: 0 });
  });

  it('gives none for a line with neither', () => {
    expect(lineAmount({ price: null, qty: null })).toEqual({ kind: 'none' });
    expect(lineAmount({})).toEqual({ kind: 'none' });
  });
});
