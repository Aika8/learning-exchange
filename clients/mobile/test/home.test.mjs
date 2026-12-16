import { test } from 'node:test';
import assert from 'node:assert/strict';
import { amberPieces, cashTotal, findBalance, showsInOrders, silkPieces } from '../src/home.ts';
import { formatMinor } from '../src/money.ts';
import { scaleOf } from '../src/statement.ts';

const b = (asset, available, reserved = 0) => ({ asset, available, reserved });

test('no me yet: no balances, dash for SILK, 0 AMBER, no «in orders» line', () => {
  assert.equal(findBalance(undefined, 'SPARK'), undefined);
  assert.equal(silkPieces(undefined), '—');
  assert.equal(amberPieces(undefined), 0);
  assert.equal(showsInOrders(undefined), false);
});

test('cash only: SPARK found, SILK dash, AMBER 0', () => {
  const balances = [b('SPARK', 1_000_000)];
  assert.deepEqual(findBalance(balances, 'SPARK'), b('SPARK', 1_000_000));
  assert.equal(findBalance(balances, 'SILK'), undefined);
  assert.equal(silkPieces(balances), '—');
  assert.equal(amberPieces(balances), 0);
  assert.equal(cashTotal(balances[0]), 1_000_000);
});

test('cash total is available + reserved; «in orders» shows only when reserved > 0', () => {
  assert.equal(cashTotal(b('SPARK', 900_000, 100_000)), 1_000_000);
  assert.equal(showsInOrders(b('SPARK', 900_000, 0)), false);
  assert.equal(showsInOrders(b('SPARK', 900_000, 1)), true);
});

test('piece counts read available, not reserved', () => {
  const balances = [b('SPARK', 10), b('AMBER', 7, 3), b('SILK', 0, 5)];
  assert.equal(amberPieces(balances), 7);
  assert.equal(silkPieces(balances), 0);
});

test('an unknown asset is ignored by the rows and formats as whole units', () => {
  const balances = [b('SPARK', 100), b('NOPE', 42)];
  assert.equal(findBalance(balances, 'NOPE').available, 42);
  assert.equal(silkPieces(balances), '—');
  assert.equal(amberPieces(balances), 0);
  assert.equal(scaleOf('NOPE'), 0);
  assert.equal(formatMinor(42, scaleOf('NOPE'), 'en'), '42');
});

test('a negative balance still computes and formats without throwing', () => {
  const cash = b('SPARK', -150, 50);
  assert.equal(cashTotal(cash), -100);
  assert.equal(showsInOrders(cash), true);
  assert.equal(formatMinor(cashTotal(cash), scaleOf('SPARK'), 'en'), '−1.00');
  assert.equal(silkPieces([b('SILK', -2)]), -2);
  assert.equal(amberPieces([b('AMBER', -3)]), -3);
  assert.equal(showsInOrders(b('SILK', 1, -1)), false);
});
