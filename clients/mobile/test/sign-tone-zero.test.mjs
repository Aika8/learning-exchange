import { test } from 'node:test';
import assert from 'node:assert/strict';
import { signTone } from '../src/review.ts';
import { formatR } from '../src/finance.ts';

test('signTone is neutral exactly when formatR prints "0 R"', () => {
  for (const v of [0.4, -0.4, 0.99, -0.99, 1, -1, 150, -250]) {
    assert.equal(signTone(v) === 'textPrimary', formatR(v) === '0 R', `value ${v}: ${signTone(v)} vs "${formatR(v)}"`);
  }
});

test('a fraction that truncates to zero is neutral; whole values keep their colour', () => {
  assert.equal(signTone(0.4), 'textPrimary');
  assert.equal(signTone(-0.4), 'textPrimary');
  assert.equal(signTone(1), 'positive');
  assert.equal(signTone(-1), 'negative');
  assert.equal(signTone(null), 'textPrimary');
  assert.equal(signTone(undefined), 'textPrimary');
  assert.equal(signTone(0), 'textPrimary');
});
