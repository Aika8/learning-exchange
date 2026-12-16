import { test } from 'node:test';
import assert from 'node:assert/strict';
import { checkedAt, PLAN_STORE, SESSION_STORE, withLang, withTarget, withToken } from '../src/store/transitions.ts';

test('withTarget returns new objects and never mutates its input', () => {
  const targets = { SPARK: 6000 };
  const state = Object.freeze({ targetsBps: Object.freeze(targets) });
  const next = withTarget(state, 'BOND', 4000);
  assert.notEqual(next.targetsBps, state.targetsBps);
  assert.deepEqual(state.targetsBps, { SPARK: 6000 });
  assert.deepEqual(next.targetsBps, { SPARK: 6000, BOND: 4000 });
});

test('setting a second target keeps the first; setting the same asset replaces only it', () => {
  const one = withTarget({ targetsBps: {} }, 'SPARK', 6000);
  const two = withTarget(one, 'BOND', 4000);
  assert.deepEqual(two.targetsBps, { SPARK: 6000, BOND: 4000 });
  assert.deepEqual(withTarget(two, 'SPARK', 5000).targetsBps, { SPARK: 5000, BOND: 4000 });
  assert.deepEqual(one.targetsBps, { SPARK: 6000 });
});

test('checkedAt, withToken and withLang build the partial state', () => {
  assert.deepEqual(checkedAt(1_700_000), { lastCheck: 1_700_000 });
  assert.deepEqual(withToken('t-1'), { token: 't-1' });
  assert.deepEqual(withToken(null), { token: null });
  assert.deepEqual(withLang('en'), { lang: 'en' });
});

test('storage names never change', () => {
  assert.equal(SESSION_STORE, 'vetrilo-session',
    'renaming the session storage key silently logs every user out');
  assert.equal(PLAN_STORE, 'vetrilo-plan',
    'renaming the plan storage key silently loses every user\'s rebalancing plan');
});
