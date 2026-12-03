import { test } from 'node:test';
import assert from 'node:assert/strict';
import { formatR } from '../src/finance.ts';

// AUTO-20261201-20: the "+" is decided after truncating toward zero, like signedPercent, so 0.4 prints "0 R".

test('a fraction that truncates to zero prints "0 R" with no sign', () => {
  for (const v of [0.4, 0.99, -0.4, -0.99, 0, -0]) {
    assert.equal(formatR(v), '0 R', `formatR(${v})`);
  }
});

test('values that stay non-zero keep their sign', () => {
  assert.equal(formatR(250), '+2.5 R');
  assert.equal(formatR(-140), '−1.4 R');
  assert.equal(formatR(1.5), '+0.01 R');
  assert.equal(formatR(-1.5), '−0.01 R');
  assert.equal(formatR(250, ','), '+2,5 R');
});
