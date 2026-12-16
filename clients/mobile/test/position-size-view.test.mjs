import { test } from 'node:test';
import assert from 'node:assert/strict';
import { atrPositionSize, positionSize, stopFromDistance } from '../src/finance.ts';
import { sizeFor } from '../src/positionSizeView.ts';

const math = { positionSize, atrPositionSize, stopFromDistance };
const base = { capital: 1_000_000, riskBps: 100, entry: 10_500, stop: 0, atr: null, kX100: 200, side: 'BUY' };

test('PRICE: a long with the stop below the entry is protected by a SELL stop', () => {
  const v = sizeFor('PRICE', { ...base, stop: 10_000 }, math);
  assert.deepEqual(v.result, { qty: 20, riskBudget: 10_000, atRisk: 10_000, distance: 500 });
  assert.equal(v.stop, 10_000);
  assert.equal(v.side, 'SELL');
  assert.equal(v.riskMoney, 10_000);
});

test('PRICE: a short (stop above the entry) is protected by a BUY stop', () => {
  const v = sizeFor('PRICE', { ...base, entry: 10_000, stop: 10_300 }, math);
  assert.deepEqual(v.result, { qty: 33, riskBudget: 10_000, atRisk: 9_900, distance: 300 });
  assert.equal(v.side, 'BUY');
});

test('PRICE with an empty stop: no result, no stop, SELL side as before', () => {
  const v = sizeFor('PRICE', base, math);
  assert.deepEqual(v, { result: null, stop: null, side: 'SELL', riskMoney: null });
});

test('ATR: a long gets a stop k × ATR below the entry and a protective SELL; a short a BUY above', () => {
  const long = sizeFor('ATR', { ...base, atr: 150 }, math);
  assert.deepEqual(long.result, { distance: 300, qty: 33, riskBudget: 10_000, atRisk: 9_900 });
  assert.equal(long.stop, 10_200);
  assert.equal(long.side, 'SELL');
  const short = sizeFor('ATR', { ...base, atr: 150, side: 'SELL' }, math);
  assert.equal(short.stop, 10_800);
  assert.equal(short.side, 'BUY');
});

test('ATR not ready → null result and stop, the chosen side kept', () => {
  assert.deepEqual(sizeFor('ATR', base, math), { result: null, stop: null, side: 'BUY', riskMoney: null });
});

test('zero risk budget → null risk money', () => {
  // 0.99 capital at 1% → budget floors to 0: a result, but nothing to journal as planned risk.
  const v = sizeFor('PRICE', { ...base, capital: 99, stop: 10_000 }, math);
  assert.equal(v.result.riskBudget, 0);
  assert.equal(v.riskMoney, null);
  assert.equal(sizeFor('PRICE', { ...base, riskBps: 0, stop: 10_000 }, math).riskMoney, null);
});
