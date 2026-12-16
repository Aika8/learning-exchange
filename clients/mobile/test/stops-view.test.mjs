import { test } from 'node:test';
import assert from 'node:assert/strict';
import { FIRED, levelParts, stateTone } from '../src/stopsView.ts';

const base = { triggerPrice: 10_000, limitPrice: 9_900, activationPrice: 11_000, offset: 200 };

test('levels by kind: stop-market shows only the trigger', () => {
  assert.deepEqual(levelParts({ ...base, kind: 'STOP_MARKET' }), [{ key: 'triggerShort', price: 10_000 }]);
});

test('levels by kind: stop-limit shows trigger and limit', () => {
  assert.deepEqual(levelParts({ ...base, kind: 'STOP_LIMIT' }), [
    { key: 'triggerShort', price: 10_000 },
    { key: 'limitShort', price: 9_900 },
  ]);
});

test('levels by kind: trailing TP shows only activation and offset', () => {
  assert.deepEqual(levelParts({ ...base, kind: 'TRAILING_TP' }), [{ key: 'tpShort', price: 11_000, offset: 200 }]);
});

test('levels by kind: TP/SL with a limit price shows trigger, limit and TP', () => {
  assert.deepEqual(levelParts({ ...base, kind: 'TP_SL' }), [
    { key: 'triggerShort', price: 10_000 },
    { key: 'limitShort', price: 9_900 },
    { key: 'tpShort', price: 11_000, offset: 200 },
  ]);
});

test('levels by kind: TP/SL without a limit price skips the limit', () => {
  assert.deepEqual(levelParts({ ...base, kind: 'TP_SL', limitPrice: 0 }), [
    { key: 'triggerShort', price: 10_000 },
    { key: 'tpShort', price: 11_000, offset: 200 },
  ]);
});

test('every conditional state gets a tone', () => {
  const tones = {
    WAITING: 'muted',
    ARMED: 'muted',
    TRIGGERED: 'accent',
    SUBMITTED: 'accent',
    PARTIALLY_FILLED: 'accent',
    FILLED: 'positive',
    UNFILLED: 'negative',
    REJECTED: 'negative',
    CANCELLED: 'muted',
  };
  for (const [state, tone] of Object.entries(tones)) assert.equal(stateTone(state), tone, state);
});

test('fired set: the states after the trigger, not waiting, armed or cancelled', () => {
  assert.deepEqual([...FIRED].sort(), ['FILLED', 'PARTIALLY_FILLED', 'REJECTED', 'SUBMITTED', 'TRIGGERED', 'UNFILLED']);
});
