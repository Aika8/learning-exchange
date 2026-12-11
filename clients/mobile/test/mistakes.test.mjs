import { test } from 'node:test';
import assert from 'node:assert/strict';
import { groupMistakes, mistakeText } from '../src/mistakes.ts';

// LE-320: the review screen shows one row per mistake code — count, instruments, latest time — most frequent first,
// then the most recent; an empty list gives no rows (the screen then shows no card).
const m = (code, instrument, at, detail = '') => ({ code, instrument, at, detail });

test('an empty list gives an empty array', () => {
  assert.deepEqual(groupMistakes([]), []);
});

test('one row per code with its count, distinct sorted instruments and the latest time', () => {
  const rows = groupMistakes([
    m('B3_NO_REASON', 'VTR', 100),
    m('B3_NO_REASON', 'ALM', 300),
    m('B3_NO_REASON', 'VTR', 200),
  ]);
  assert.equal(rows.length, 1);
  const [g] = rows;
  assert.equal(g.code, 'B3_NO_REASON');
  assert.equal(g.count, 3);
  assert.deepEqual(g.instruments, ['ALM', 'VTR']);
  assert.equal(g.latestAt, 300);
  assert.equal(g.latest.instrument, 'ALM');
});

test('ordered by count, then by the latest time, then by code', () => {
  const rows = groupMistakes([
    m('B9_IN_STORM', 'VTR', 900),
    m('B3_NO_REASON', 'VTR', 100),
    m('B3_NO_REASON', 'VTR', 200),
    m('B10_REVENGE', 'VTR', 500),
    m('B1_CHASING_A_MOVE', 'VTR', 500),
  ]);
  assert.deepEqual(rows.map((g) => g.code), ['B3_NO_REASON', 'B9_IN_STORM', 'B10_REVENGE', 'B1_CHASING_A_MOVE']);
});

test('the order does not depend on the input order', () => {
  const list = [m('B4_WIDE_SPREAD', 'A', 10), m('B7_NO_EXIT_PLAN', 'B', 20), m('B4_WIDE_SPREAD', 'C', 5), m('B9_IN_STORM', 'A', 20)];
  const codes = (l) => groupMistakes(l).map((g) => g.code);
  assert.deepEqual(codes(list), codes([...list].reverse()));
  assert.deepEqual(codes(list), ['B4_WIDE_SPREAD', 'B7_NO_EXIT_PLAN', 'B9_IN_STORM']);
});

test('the row is worded from the latest case of its code', () => {
  const rows = groupMistakes([
    m('B2_BEFORE_REPORT', 'VTR', 100, 'daysBefore=3'),
    m('B2_BEFORE_REPORT', 'VTR', 400, 'daysBefore=1'),
  ]);
  const fmt = { money: String, percent: String };
  const t = (key, v) => `${key}:${JSON.stringify(v)}`;
  assert.equal(mistakeText(rows[0].latest, t, fmt), 'mistakes.B2_BEFORE_REPORT:{"days":"1"}');
});

test('an unknown code still gets its own row', () => {
  const rows = groupMistakes([m('B5_EARLY_RISE', 'VTR', 1), m('B3_NO_REASON', 'VTR', 2)]);
  assert.deepEqual(rows.map((g) => [g.code, g.count]), [['B3_NO_REASON', 1], ['B5_EARLY_RISE', 1]]);
});
