import { test } from 'node:test';
import assert from 'node:assert/strict';
import { nextCheckAt, parseTargetPercent, portfolioValues, shareBps } from '../src/planView.ts';
import { HALF_YEAR_DAYS } from '../src/m4.ts';

const b = (asset, available, reserved = 0) => ({ asset, available, reserved });

test('no holdings: only the SPARK cash, available + reserved', () => {
  assert.deepEqual(portfolioValues([b('SPARK', 1_000, 250)], [], []), { SPARK: 1_250 });
  assert.deepEqual(portfolioValues(undefined, [], []), {});
});

test('a holding is valued at its last price / 10^qtyScale, floored; one without a price is skipped', () => {
  const balances = [b('SPARK', 500), b('IDX', 3, 2), b('SILK', 7), b('FORGE', 0)];
  const priced = [
    { id: 'IDX-SPARK', qtyScale: 1 },
    { id: 'SILK-SPARK', qtyScale: 0 },
  ];
  // IDX: 5 × 333 / 10 = 166.5 → 166; SILK has no price yet.
  assert.deepEqual(portfolioValues(balances, priced, [333, undefined]), { SPARK: 500, IDX: 166 });
  assert.deepEqual(portfolioValues(balances, priced, [333, null]), { SPARK: 500, IDX: 166 });
  assert.deepEqual(portfolioValues(balances, priced, [333, 40]), { SPARK: 500, IDX: 166, SILK: 280 });
});

test('a zero holding is not valued even with a price', () => {
  assert.deepEqual(portfolioValues([b('FORGE', 0)], [{ id: 'FORGE-SPARK', qtyScale: 0 }], [10]), {});
});

test('share in bps, rounded; total 0 → share 0', () => {
  assert.equal(shareBps(1, 3), 3_333);
  assert.equal(shareBps(2, 3), 6_667);
  assert.equal(shareBps(500, 500), 10_000);
  assert.equal(shareBps(0, 0), 0);
});

test('target field: whole percent 0–100 → bps', () => {
  assert.equal(parseTargetPercent('55,5'), 5_500);
  assert.equal(parseTargetPercent('55.5'), 5_500);
  assert.equal(parseTargetPercent('150'), 10_000);
  assert.equal(parseTargetPercent('abc'), 0);
  assert.equal(parseTargetPercent(''), 0);
  assert.equal(parseTargetPercent('-5'), 0);
  assert.equal(parseTargetPercent('40'), 4_000);
});

test('next check: half a year of bank days after the last; null before the first', () => {
  assert.equal(nextCheckAt(null, 60_000, HALF_YEAR_DAYS), null);
  assert.equal(nextCheckAt(1_000, 60_000, HALF_YEAR_DAYS), 1_000 + 182 * 60_000);
});
