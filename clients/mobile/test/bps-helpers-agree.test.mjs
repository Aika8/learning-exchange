import { test } from 'node:test';
import assert from 'node:assert/strict';
import { bpsToPercent } from '../src/finance.ts';
import { formatX100 } from '../src/m2b.ts';

// finance.ts and m2b.ts each keep their own copy of the "×100 integer → decimal string" rule so both stay
// import-free (LE-393, DECISIONS.md). This test is what keeps the two copies from drifting apart.

test('bpsToPercent and formatX100 agree on every integer in −10001…10001', () => {
  for (let v = -10_001; v <= 10_001; v++) {
    assert.equal(bpsToPercent(v), formatX100(v), `value ${v}`);
    assert.equal(bpsToPercent(v, ','), formatX100(v, ','), `value ${v} with ","`);
  }
});

test('they agree on the rounding edges: fractions are truncated toward zero the same way', () => {
  const edges = [0.4, 0.5, 0.99, -0.4, -0.5, -0.99, 99.5, 99.99, -99.5, -99.99, 100.5, -100.5, 9_999.9, -9_999.9, -0];
  for (const v of edges) {
    assert.equal(bpsToPercent(v), formatX100(v), `value ${v}`);
  }
});

test('the shared rule itself, so both are not wrong together', () => {
  const cases = [[0, '0'], [1, '0.01'], [10, '0.1'], [100, '1'], [450, '4.5'], [-1200, '−12'], [-10_001, '−100.01'], [10_001, '100.01']];
  for (const [v, s] of cases) {
    assert.equal(bpsToPercent(v), s, `bpsToPercent(${v})`);
    assert.equal(formatX100(v), s, `formatX100(${v})`);
  }
});
