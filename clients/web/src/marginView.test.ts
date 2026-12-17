// LE-274: the margin panel's reference price and position filter, outside the component.
import { describe, expect, it } from 'vitest';
import { marginReferencePrice, positionsOf } from './marginView';

const lvl = (price: number) => ({ price, qty: 1, orders: 1 });

describe('marginReferencePrice', () => {
  const book = { bids: [lvl(990), lvl(980)], asks: [lvl(1010), lvl(1020)], lastPrice: 1000 };

  it('takes the best ask for BUY and the best bid for SELL', () => {
    expect(marginReferencePrice(book, 'BUY')).toBe(1010);
    expect(marginReferencePrice(book, 'SELL')).toBe(990);
  });

  it('falls back to the last price on an empty book', () => {
    const empty = { bids: [], asks: [], lastPrice: 1000 };
    expect(marginReferencePrice(empty, 'BUY')).toBe(1000);
    expect(marginReferencePrice(empty, 'SELL')).toBe(1000);
  });

  it('falls back per side: only the empty side uses the last price', () => {
    const oneSided = { bids: [lvl(990)], asks: [], lastPrice: 1000 };
    expect(marginReferencePrice(oneSided, 'BUY')).toBe(1000);
    expect(marginReferencePrice(oneSided, 'SELL')).toBe(990);
  });

  it('is null on an empty book without a last price, and without a book', () => {
    expect(marginReferencePrice({ bids: [], asks: [], lastPrice: null }, 'BUY')).toBeNull();
    expect(marginReferencePrice({ bids: [], asks: [] } as never, 'SELL')).toBeNull();
    expect(marginReferencePrice(null, 'BUY')).toBeNull();
    expect(marginReferencePrice(undefined, 'SELL')).toBeNull();
  });
});

describe('positionsOf', () => {
  const ps = [
    { positionId: 1, instrument: 'VTR-KZT' },
    { positionId: 2, instrument: 'OTHER' },
    { positionId: 3, instrument: 'VTR-KZT' },
  ];

  it('keeps only this instrument, in server order', () => {
    expect(positionsOf(ps, 'VTR-KZT').map((p) => p.positionId)).toEqual([1, 3]);
  });

  it('is empty with no data or an unknown instrument', () => {
    expect(positionsOf(undefined, 'VTR-KZT')).toEqual([]);
    expect(positionsOf(null, 'VTR-KZT')).toEqual([]);
    expect(positionsOf(ps, 'NONE')).toEqual([]);
  });
});
