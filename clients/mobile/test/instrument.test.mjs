import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { TAPE_SIZE, detailLink, ordersOf, sideMark, tapeSlice, tradingDisabled } from '../src/instrument.ts';

test('my orders: only this instrument, order kept; empty and missing lists give []', () => {
  const orders = [
    { orderId: 1, instrument: 'SILK-SPARK' },
    { orderId: 2, instrument: 'AMBER-SPARK' },
    { orderId: 3, instrument: 'SILK-SPARK' },
  ];
  assert.deepEqual(ordersOf(orders, 'SILK-SPARK').map((o) => o.orderId), [1, 3]);
  assert.deepEqual(ordersOf(orders, 'NOPE-SPARK'), []);
  assert.deepEqual(ordersOf([], 'SILK-SPARK'), []);
  assert.deepEqual(ordersOf(undefined, 'SILK-SPARK'), []);
});

test('buy/sell disabled only when halted; open and unknown instruments keep them enabled', () => {
  assert.equal(tradingDisabled({ tradingOpen: false }), true);
  assert.equal(tradingDisabled({ tradingOpen: true }), false);
  assert.equal(tradingDisabled(undefined), false);
  assert.equal(tradingDisabled(null), false);
});

test('every instrument kind of the API maps to its detail link', () => {
  const schema = readFileSync(new URL('../src/api/schema.d.ts', import.meta.url), 'utf8');
  const union = schema.match(/kind: ("[A-Z]+"(?: \| "[A-Z]+")*);/);
  assert.ok(union, 'Instrument.kind union found in schema.d.ts');
  const kinds = [...union[1].matchAll(/"([A-Z]+)"/g)].map((m) => m[1]).sort();
  assert.deepEqual(kinds, ['BOND', 'FUND', 'FX', 'STOCK']);
  const expected = {
    STOCK: { pathname: '/company', testID: 'open-company', labelKey: 'instrument.companyCard' },
    FUND: { pathname: '/funds', testID: 'open-fund', labelKey: 'instrument.fundCard' },
    BOND: { pathname: '/bonds', testID: 'open-bond', labelKey: 'instrument.bondCard' },
    FX: null,
  };
  for (const k of kinds) assert.deepEqual(detailLink(k), expected[k], k);
  assert.equal(detailLink('SOMETHING-NEW'), null);
});

test('order row mark: ▲/bid for BUY, ▼/ask for SELL', () => {
  assert.deepEqual(sideMark('BUY'), { arrow: '▲', tone: 'bid' });
  assert.deepEqual(sideMark('SELL'), { arrow: '▼', tone: 'ask' });
});

test('tape: first 8 trades; fewer pass as is; empty and missing give []', () => {
  assert.equal(TAPE_SIZE, 8);
  const trades = Array.from({ length: 12 }, (_, i) => ({ tradeId: i }));
  assert.deepEqual(tapeSlice(trades).map((t) => t.tradeId), [0, 1, 2, 3, 4, 5, 6, 7]);
  assert.deepEqual(tapeSlice(trades.slice(0, 3)), trades.slice(0, 3));
  assert.deepEqual(tapeSlice([]), []);
  assert.deepEqual(tapeSlice(undefined), []);
});
