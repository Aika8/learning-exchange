import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ACCOUNT_KEYS, displayName, mergeTrades, TRADES_CAP } from '../src/market.ts';

const catalogue = [
  { instrument: 'SPARK', kind: 'STOCK', real: { ru: 'Искра', en: 'Spark' } },
  { instrument: 'USDKZT', kind: 'FX', real: { ru: 'Доллар / тенге', en: 'Dollar / tenge' } },
];

test('display name: catalogue not loaded yet → the id', () => {
  assert.equal(displayName(undefined, 'SPARK', 'ru-RU'), 'SPARK');
  assert.equal(displayName([], 'SPARK', 'en'), 'SPARK');
});

test('display name: ru* → Russian, anything else → English', () => {
  assert.equal(displayName(catalogue, 'SPARK', 'ru-RU'), 'Искра');
  assert.equal(displayName(catalogue, 'SPARK', 'ru'), 'Искра');
  assert.equal(displayName(catalogue, 'SPARK', 'en'), 'Spark');
  assert.equal(displayName(catalogue, 'USDKZT', 'en-US'), 'Dollar / tenge');
  assert.equal(displayName(catalogue, 'SPARK', 'kk'), 'Spark');
});

test('display name: an id the catalogue does not know → the id', () => {
  assert.equal(displayName(catalogue, 'NOPE', 'ru-RU'), 'NOPE');
});

test('account keys: what an account nudge refetches', () => {
  assert.deepEqual([...ACCOUNT_KEYS], ['me', 'orders', 'conditional', 'savings', 'statement', 'achievements']);
});

test('trades tape: the incoming batch reversed on top, newest first', () => {
  assert.deepEqual(mergeTrades([3, 2, 1], [4, 5, 6], 20), [6, 5, 4, 3, 2, 1]);
});

test('trades tape: a batch bigger than the cap keeps only its newest', () => {
  const batch = Array.from({ length: 25 }, (_, i) => i + 1); // oldest 1 … newest 25
  const tape = mergeTrades([0], batch, TRADES_CAP);
  assert.equal(TRADES_CAP, 20);
  assert.equal(tape.length, 20);
  assert.equal(tape[0], 25);
  assert.equal(tape[19], 6);
});

test('trades tape: an empty batch leaves the tape as it was, cut to the cap', () => {
  assert.deepEqual(mergeTrades([3, 2, 1], [], 20), [3, 2, 1]);
  assert.deepEqual(mergeTrades([3, 2, 1], [], 2), [3, 2]);
  assert.deepEqual(mergeTrades([], [], 20), []);
});

test('trades tape: two batches in a row keep the order, later batch on top', () => {
  const first = mergeTrades([], ['a1', 'a2'], 20);
  assert.deepEqual(first, ['a2', 'a1']);
  assert.deepEqual(mergeTrades(first, ['b1', 'b2'], 20), ['b2', 'b1', 'a2', 'a1']);
});

test('trades tape: inputs are not changed', () => {
  const prev = [2, 1];
  const incoming = [3, 4];
  mergeTrades(prev, incoming, 20);
  assert.deepEqual(prev, [2, 1]);
  assert.deepEqual(incoming, [3, 4]);
});
