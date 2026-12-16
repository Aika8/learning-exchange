import { test } from 'node:test';
import assert from 'node:assert/strict';
import { parseToMinor } from '../src/money.ts';
import {
  chosenSymbol,
  currencyOf,
  paperOpenRequest,
  paperShownPrice,
  pnlPrefix,
  pnlTone,
  recentDecisions,
  scaleOf,
} from '../src/realView.ts';

const quotes = [
  { symbol: 'GOLD', scale: 2, quoteCurrency: 'USD' },
  { symbol: 'KZT', scale: 4, quoteCurrency: 'KZT' },
];

test('scale and currency come from the symbol quote', () => {
  assert.equal(scaleOf(quotes, 'KZT'), 4);
  assert.equal(currencyOf(quotes, 'GOLD'), 'USD');
});

test('unknown symbol or no quotes: scale 2 and empty currency', () => {
  assert.equal(scaleOf(quotes, 'NOPE'), 2);
  assert.equal(currencyOf(quotes, 'NOPE'), '');
  assert.equal(scaleOf([], 'GOLD'), 2);
  assert.equal(currencyOf([], 'GOLD'), '');
});

test('chosen symbol: picked wins, else the first quote, else null', () => {
  assert.equal(chosenSymbol('KZT', quotes), 'KZT');
  assert.equal(chosenSymbol(null, quotes), 'GOLD');
  assert.equal(chosenSymbol(null, []), null);
});

test('recent decisions: unsorted dates come out newest first, at most six', () => {
  const history = [3, 9, 1, 7, 5, 8, 2, 6].map((date) => ({ date, rateBps: date * 100 }));
  const before = history.map((d) => d.date);
  assert.deepEqual(recentDecisions(history).map((d) => d.date), [9, 8, 7, 6, 5, 3]);
  assert.deepEqual(history.map((d) => d.date), before, 'input is not changed');
});

test('recent decisions: fewer than six are all kept, sorted', () => {
  const history = [{ date: 10, rateBps: 1 }, { date: 30, rateBps: 3 }, { date: 20, rateBps: 2 }];
  assert.deepEqual(recentDecisions(history).map((d) => d.date), [30, 20, 10]);
  assert.deepEqual(recentDecisions([]), []);
});

test('shown price: exit for a closed position, current when there is no exit price', () => {
  assert.equal(paperShownPrice({ exitPrice: 12_000, currentPrice: 13_000 }), 12_000);
  assert.equal(paperShownPrice({ exitPrice: null, currentPrice: 13_000 }), 13_000);
  assert.equal(paperShownPrice({ currentPrice: 13_000 }), 13_000);
});

test('P&L prefix and tone at -1, 0, +1', () => {
  assert.equal(pnlPrefix(-1), '');
  assert.equal(pnlPrefix(0), '');
  assert.equal(pnlPrefix(1), '+');
  assert.equal(pnlTone(-1), 'negative');
  assert.equal(pnlTone(0), 'positive');
  assert.equal(pnlTone(1), 'positive');
});

test('open request: built from a parsed quantity, null when it does not parse', () => {
  assert.deepEqual(paperOpenRequest('GOLD', 'BUY', parseToMinor('3', 0)), { symbol: 'GOLD', side: 'BUY', qty: 3 });
  assert.equal(paperOpenRequest('GOLD', 'SELL', parseToMinor('abc', 0)), null);
  assert.equal(paperOpenRequest('GOLD', 'SELL', null), null);
});
