import { test } from 'node:test';
import assert from 'node:assert/strict';
import { groupLabelKey, groupTestId, rText, signTone } from '../src/review.ts';
import { formatR } from '../src/finance.ts';

test('result and R colour: missing or zero is neutral, a gain green, a loss red', () => {
  assert.equal(signTone(null), 'textPrimary');
  assert.equal(signTone(undefined), 'textPrimary');
  assert.equal(signTone(0), 'textPrimary');
  assert.equal(signTone(150), 'positive');
  assert.equal(signTone(1), 'positive');
  assert.equal(signTone(-1), 'negative');
  assert.equal(signTone(-250_00), 'negative');
});

test('R text: a dash with no planned risk, else the shared R formatter', () => {
  const fmt = (v) => formatR(v, ',');
  assert.equal(rText(null, fmt), '—');
  assert.equal(rText(undefined, fmt), '—');
  assert.equal(rText(150, fmt), formatR(150, ','));
  assert.equal(rText(-100, fmt), formatR(-100, ','));
  assert.equal(rText(0, fmt), formatR(0, ','));
});

test('group label: NONE has its own key, the rest live under mood / marketState', () => {
  assert.equal(groupLabelKey('NONE', 'mood'), 'review.none');
  assert.equal(groupLabelKey('NONE', 'marketState'), 'review.none');
  assert.equal(groupLabelKey('CALM', 'mood'), 'mood.CALM');
  assert.equal(groupLabelKey('TREND_UP', 'marketState'), 'marketState.TREND_UP');
});

test('group row testID', () => {
  assert.equal(groupTestId('CALM', 'mood'), 'review-mood-CALM');
  assert.equal(groupTestId('NONE', 'marketState'), 'review-marketState-NONE');
});
