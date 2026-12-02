import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { bestPrices } from '../src/fx.ts';
import { bpsToPercent, spreadInfo } from '../src/finance.ts';

// The order book (src/components/OrderBook.tsx) shows the spread as spreadInfo of the book's best prices (LE-392):
// the same integer bps of the mid that the FX screen shows.
const spreadOfBook = (book) => {
  const { bid, ask } = bestPrices(book);
  return bid !== undefined && ask !== undefined ? spreadInfo(bid, ask) : null;
};

test('a two-sided book: absolute spread and bps of the mid, rounded half up', () => {
  const book = { bids: [{ price: 9_950, qty: 3 }, { price: 9_900, qty: 5 }], asks: [{ price: 10_050, qty: 2 }, { price: 10_100, qty: 7 }] };
  assert.deepEqual(spreadOfBook(book), { spread: 100, mid: 10_000, spreadBps: 100 });
  assert.equal(bpsToPercent(spreadOfBook(book).spreadBps, ','), '1');
  // A narrow book: 3 / 10 001.5 → mid 10 001 → 2.9997 bps → 3.
  const narrow = { bids: [{ price: 10_000, qty: 1 }], asks: [{ price: 10_003, qty: 1 }] };
  assert.deepEqual(spreadOfBook(narrow), { spread: 3, mid: 10_001, spreadBps: 3 });
  assert.equal(bpsToPercent(3, ','), '0,03');
});

test('one side empty: no spread', () => {
  assert.equal(spreadOfBook({ bids: [], asks: [{ price: 10_050, qty: 2 }] }), null);
  assert.equal(spreadOfBook({ bids: [{ price: 9_950, qty: 3 }], asks: [] }), null);
  assert.equal(spreadOfBook({ bids: [], asks: [] }), null);
});

// The component itself (react-native cannot load under node:test): the spread line must come from spreadInfo and
// bpsToPercent, never from a float formula against the best ask.
test('OrderBook.tsx shows spreadInfo of bestPrices, with no float spread formula', () => {
  const src = readFileSync(new URL('../src/components/OrderBook.tsx', import.meta.url), 'utf8');
  assert.match(src, /import \{[^}]*\bspreadInfo\b[^}]*\} from '\.\.\/finance'/);
  assert.match(src, /import \{[^}]*\bbestPrices\b[^}]*\} from '\.\.\/fx'/);
  assert.match(src, /bestPrices\(book\)/);
  assert.match(src, /spreadInfo\(bestBid, bestAsk\)/);
  const at = src.indexOf('testID="spread"');
  const line = at < 0 ? null : src.slice(at, src.indexOf('</Text>', at));
  assert.ok(line, 'OrderBook.tsx has no Text with testID="spread"');
  assert.match(line, /bpsToPercent\(s\.spreadBps, dec\)/);
  assert.match(line, /fmt\(s\.spread\)/);
  assert.doesNotMatch(src, /\/\s*bestAsk\b/, 'a float division by the best ask is back');
  assert.doesNotMatch(src, /toLocaleString\(/, 'the percent is formatted outside bpsToPercent');
});
