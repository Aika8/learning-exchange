import { test } from 'node:test';
import assert from 'node:assert/strict';
import { feeOf, fxQuote } from '../src/finance.ts';
import { parseToMinor } from '../src/money.ts';
import { bestFor, journalNote, previewPrice, ticketErrors, ticketPreview } from '../src/ticket.ts';

const book = { bids: [{ price: 9_900 }, { price: 9_800 }], asks: [{ price: 10_100 }, { price: 10_200 }] };

test('best price: BUY takes the best ask, SELL the best bid', () => {
  assert.equal(bestFor('BUY', book), 10_100);
  assert.equal(bestFor('SELL', book), 9_900);
});

test('best price: empty or missing book gives null', () => {
  assert.equal(bestFor('BUY', { bids: [], asks: [] }), null);
  assert.equal(bestFor('SELL', { bids: [], asks: [] }), null);
  assert.equal(bestFor('BUY', null), null);
  assert.equal(bestFor('SELL', undefined), null);
});

test('preview price: limit uses the typed price, market the best price', () => {
  assert.equal(previewPrice('LIMIT', 10_000, 10_100), 10_000);
  assert.equal(previewPrice('LIMIT', null, 10_100), null);
  assert.equal(previewPrice('MARKET', 10_000, 10_100), 10_100);
});

test('market order without a book has no preview', () => {
  const price = previewPrice('MARKET', null, bestFor('BUY', null));
  assert.equal(price, null);
  assert.equal(ticketPreview(price, 5, 10, feeOf), null);
});

test('preview: notional = price × qty, fee rounds down', () => {
  assert.deepEqual(ticketPreview(10_100, 3, 10, feeOf), { notional: 30_300, fee: 30 });
  assert.deepEqual(ticketPreview(999, 1, 5, feeOf), { notional: 999, fee: 0 });
  assert.equal(ticketPreview(10_100, 0, 10, feeOf), null);
  assert.equal(ticketPreview(10_100, null, 10, feeOf), null);
});

test('feeOf: floor(notional × bps / 10 000), and fxQuote uses it', () => {
  assert.equal(feeOf(999, 5), 0);
  assert.equal(feeOf(20_000, 5), 10);
  assert.equal(feeOf(19_999, 5), 9);
  const q = fxQuote('BUY', 7, 9_900, 10_100, 5);
  assert.equal(q.fee, feeOf(q.notional, 5));
});

test('journal: null when nothing is filled', () => {
  assert.equal(journalNote('', null, null, null), null);
  assert.equal(journalNote('   ', null, null, null), null);
  assert.equal(journalNote('', null, null, 0), null);
});

test('journal: today\'s shape, nulls included; risk 0 or below is not sent', () => {
  assert.deepEqual(journalNote('  breakout  ', null, null, null), { why: 'breakout', marketState: null, mood: null, plannedRisk: null });
  assert.deepEqual(journalNote('', 'RANGE', 'CALM', 5_000), { why: null, marketState: 'RANGE', mood: 'CALM', plannedRisk: 5_000 });
  assert.deepEqual(journalNote('', null, 'FOMO', 0), { why: null, marketState: null, mood: 'FOMO', plannedRisk: null });
  assert.deepEqual(journalNote('', null, null, -100), { why: null, marketState: null, mood: null, plannedRisk: null });
});

test('field errors: same message keys as before', () => {
  const scales = { priceScale: 2, qtyScale: 0 };
  assert.deepEqual(ticketErrors('LIMIT', '101.00', '3', scales, parseToMinor), []);
  assert.deepEqual(ticketErrors('LIMIT', 'abc', '3', scales, parseToMinor), [{ path: 'price', message: 'ticket.errPrice' }]);
  assert.deepEqual(ticketErrors('MARKET', '', '3', scales, parseToMinor), []);
  assert.deepEqual(ticketErrors('MARKET', '', 'x', scales, parseToMinor), [{ path: 'qty', message: 'ticket.errQty' }]);
  assert.deepEqual(ticketErrors('LIMIT', '', '', scales, parseToMinor), [
    { path: 'price', message: 'ticket.errPrice' },
    { path: 'qty', message: 'ticket.errQty' },
  ]);
});
