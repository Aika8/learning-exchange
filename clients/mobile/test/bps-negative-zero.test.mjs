import { test } from 'node:test';
import assert from 'node:assert/strict';
import { bpsToPercent } from '../src/finance.ts';
import { formatX100, signedPercent } from '../src/m2b.ts';

// AUTO-20261201-18: the sign is taken after truncating toward zero, so a fraction that truncates to 0 prints no "−".

test('a negative fraction that truncates to zero prints "0", not "−0"', () => {
  for (const v of [-0.4, -0.5, -0.99, -0]) {
    assert.equal(bpsToPercent(v), '0', `bpsToPercent(${v})`);
    assert.equal(formatX100(v), '0', `formatX100(${v})`);
    assert.equal(signedPercent(v), '0%', `signedPercent(${v})`);
  }
});

test('a positive fraction that truncates to zero gets no "+" either', () => {
  for (const v of [0.4, 0.99]) {
    assert.equal(signedPercent(v), '0%', `signedPercent(${v})`);
  }
});

test('values that stay non-zero after truncating keep their sign', () => {
  assert.equal(bpsToPercent(-1.5), '−0.01');
  assert.equal(formatX100(-1.5), '−0.01');
  assert.equal(signedPercent(-1.5), '−0.01%');
  assert.equal(signedPercent(1.5), '+0.01%');
  assert.equal(signedPercent(-1200), '−12%');
  assert.equal(signedPercent(450), '+4.5%');
});
