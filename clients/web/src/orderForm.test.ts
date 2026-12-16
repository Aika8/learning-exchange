import { describe, expect, it } from 'vitest';
import { bestFor, feeOf, orderPreview } from './orderForm';
import type * as MobileFinance from '../../mobile/src/finance';
import type * as MobileTicket from '../../mobile/src/ticket';

// Mobile's modules are loaded by Node itself (require of ESM + type stripping), not through vite: vite would read
// clients/mobile/tsconfig.json, which extends `expo/tsconfig.base` and fails when mobile's node_modules are not
// installed (`make test` runs the web tests first in a clean clone). Both files are import-free and erasable TS.
// (`process.getBuiltinModule` rather than `import 'node:module'`: web's tsc has no Node types.)
type NodeProcess = { getBuiltinModule(id: 'module'): { createRequire(url: string): (id: string) => unknown } };
const { createRequire } = (globalThis as unknown as { process: NodeProcess }).process.getBuiltinModule('module');
const nodeRequire = createRequire(import.meta.url);
const { feeOf: mobileFeeOf } = nodeRequire('../../mobile/src/finance.ts') as typeof MobileFinance;
const { bestFor: mobileBestFor } = nodeRequire('../../mobile/src/ticket.ts') as typeof MobileTicket;

const NOTIONALS = [0, 1, 199, 200, 1_000_000_000];
const FEE_BPS = [0, 1, 5, 25, 10_000];

const BOOKS = [
  null,
  undefined,
  { bids: [], asks: [] },
  { bids: [{ price: 99_50 }], asks: [] },
  { bids: [], asks: [{ price: 100_50 }] },
  { bids: [{ price: 99_50 }, { price: 99_00 }], asks: [{ price: 100_50 }, { price: 101_00 }] },
];

describe('feeOf equals mobile', () => {
  for (const n of NOTIONALS) {
    for (const bps of FEE_BPS) {
      it(`notional ${n}, ${bps} bps`, () => {
        expect(feeOf(n, bps)).toBe(mobileFeeOf(n, bps));
      });
    }
  }
  it('rounds down', () => {
    expect(feeOf(199, 25)).toBe(0);
    expect(feeOf(400, 25)).toBe(1);
  });
});

describe('bestFor equals mobile', () => {
  BOOKS.forEach((book, i) => {
    for (const side of ['BUY', 'SELL'] as const) {
      it(`book ${i}, ${side}`, () => {
        expect(bestFor(side, book)).toBe(mobileBestFor(side, book));
      });
    }
  });
  it('BUY meets the best ask, SELL the best bid', () => {
    const book = BOOKS[5]!;
    expect(bestFor('BUY', book)).toBe(100_50);
    expect(bestFor('SELL', book)).toBe(99_50);
  });
});

const base = { priceScale: 2, qtyScale: 0, feeBps: 25, book: BOOKS[5] } as const;

describe('orderPreview', () => {
  it('limit order: price × qty and its fee', () => {
    const p = orderPreview({ ...base, side: 'BUY', type: 'LIMIT', price: '100.00', qty: '3' });
    expect(p).toEqual({ priceMinor: 100_00, qtyUnits: 3, refPrice: 100_00, notional: 300_00, fee: 75, valid: true });
  });
  it('market order uses the best price of the other side', () => {
    expect(orderPreview({ ...base, side: 'BUY', type: 'MARKET', price: '1', qty: '2' }).refPrice).toBe(100_50);
    const sell = orderPreview({ ...base, side: 'SELL', type: 'MARKET', price: '', qty: '2' });
    expect(sell.priceMinor).toBeNull();
    expect(sell.notional).toBe(199_00);
    expect(sell.fee).toBe(feeOf(199_00, 25));
  });
  it('market order with an empty book: no preview, still valid to send', () => {
    for (const book of [null, { bids: [], asks: [] }]) {
      const p = orderPreview({ ...base, book, side: 'BUY', type: 'MARKET', price: '', qty: '2' });
      expect(p.refPrice).toBeNull();
      expect(p.notional).toBeNull();
      expect(p.fee).toBeNull();
      expect(p.valid).toBe(true);
    }
  });
  it('invalid qty: not valid, no preview', () => {
    for (const qty of ['', 'abc', '0', '1.5', '-1']) {
      const p = orderPreview({ ...base, side: 'BUY', type: 'LIMIT', price: '100', qty });
      expect(p.valid).toBe(false);
      expect(p.notional).toBeNull();
    }
  });
  it('limit order without a valid price: not valid', () => {
    const p = orderPreview({ ...base, side: 'SELL', type: 'LIMIT', price: '100.001', qty: '1' });
    expect(p.valid).toBe(false);
    expect(p.refPrice).toBeNull();
  });
});
