import { test } from 'node:test';
import assert from 'node:assert/strict';
import { compareParts, entryKey, entryOpacity, entryStatus, realRateTone, regimeTone, unitOf } from '../src/calendar.ts';

test('unit of an entry: rate decision in bps, storm in percent, everything else in money', () => {
  assert.equal(unitOf('RATE_DECISION'), 'bps');
  assert.equal(unitOf('STORM'), 'percent');
  for (const k of ['EARNINGS', 'CONSENSUS', 'DIVIDEND_EX', 'DIVIDEND_RECORD', 'DIVIDEND_PAY', 'COUPON', 'MATURITY']) {
    assert.equal(unitOf(k), 'money', k);
  }
});

test('comparison caption: previous, consensus, actual in that order, only the known ones', () => {
  assert.deepEqual(compareParts({}), []);
  assert.deepEqual(compareParts({ previous: null, consensus: undefined, actual: null }), []);
  assert.deepEqual(compareParts({ actual: 250, consensus: 300, previous: 275 }), [
    { key: 'calendar.previous', v: 275 },
    { key: 'calendar.consensus', v: 300 },
    { key: 'calendar.actual', v: 250 },
  ]);
  // a scheduled earnings report: only the consensus is known yet; zero is a real value, not "missing"
  assert.deepEqual(compareParts({ consensus: 0 }), [{ key: 'calendar.consensus', v: 0 }]);
});

test('entry key stays unique for two entries at the same time and kind', () => {
  const a = { at: 60_000, kind: 'DIVIDEND_EX', instrument: 'SILK-SPARK' };
  assert.equal(entryKey(a, 0), '60000-DIVIDEND_EX-SILK-SPARK-0');
  assert.notEqual(entryKey(a, 0), entryKey(a, 1));
  assert.equal(entryKey({ at: 0, kind: 'STORM', instrument: null }, 3), '0-STORM--3');
  assert.equal(entryKey({ at: 0, kind: 'STORM' }, 3), '0-STORM--3');
});

test('status: done is muted and faded, scheduled is highlighted', () => {
  assert.deepEqual(entryStatus(true), { key: 'calendar.done', tone: 'textSecondary' });
  assert.deepEqual(entryStatus(false), { key: 'calendar.scheduled', tone: 'info' });
  assert.equal(entryOpacity(true), 0.75);
  assert.equal(entryOpacity(false), 1);
});

test('bank card colours: real rate sign (zero is positive) and storm regime', () => {
  assert.equal(realRateTone(125), 'positive');
  assert.equal(realRateTone(0), 'positive');
  assert.equal(realRateTone(-1), 'negative');
  assert.equal(regimeTone('STORM'), 'negative');
  assert.equal(regimeTone('CALM'), 'textPrimary');
});
