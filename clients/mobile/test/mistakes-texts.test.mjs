import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { MISTAKE_CODES, mistakeMessage, mistakeText, parseDetail } from '../src/mistakes.ts';
import { bpsToPercent } from '../src/finance.ts';
import { formatMinor } from '../src/money.ts';

// LE-319: every mistake code the server sends has a review line in ru and en, the lines carry the same
// placeholders, and the module fills exactly those; an unknown code falls back to mistakes.OTHER.
const load = (l) => JSON.parse(readFileSync(new URL(`../src/i18n/${l}.json`, import.meta.url)));
const ru = load('ru').mistakes;
const en = load('en').mistakes;
const placeholders = (s) => [...new Set([...s.matchAll(/\{\{\s*([^},\s]+)[^}]*\}\}/g)].map((m) => m[1]))].sort();
const interpolate = (s, v) => s.replace(/\{\{\s*([^},\s]+)[^}]*\}\}/g, (_, k) => (k in v ? v[k] : `{{${k}}}`));

const fmt = { money: (minor) => formatMinor(minor, 2, 'en'), percent: (bps) => bpsToPercent(bps) };

// One detail per code, shaped as TradingMistakes writes it (backend/application/.../review/TradingMistakes.java).
const SAMPLE = {
  B1_CHASING_A_MOVE: 'first=10000 last=11400 riseBps=1400',
  B2_BEFORE_REPORT: 'reportAt=172800000 daysBefore=1',
  B3_NO_REASON: 'filledAt=1000 planWindowMs=60000',
  B4_WIDE_SPREAD: 'spread=60 median=10 quotedAt=500',
  B6_AVERAGING_DOWN: 'price=9000 avgCost=10000 held=5 added=5',
  B7_NO_EXIT_PLAN: 'held=10 covered=4',
  B8_SIZE_AFTER_LOSS: 'qty=6 median=2 lossAgoMs=60000 loss=-1250',
  B8_SIZE_AFTER_STREAK: 'qty=6 median=2 streak=3 streakAgoMs=60000',
  B9_IN_STORM: 'stormSince=0',
  B10_REVENGE: 'lossAgoMs=90000 loss=-500',
};

test('MISTAKE_CODES is the ReviewMistake.code enum of the contract', () => {
  const yaml = readFileSync(new URL('../../../api/openapi.yaml', import.meta.url), 'utf8');
  const block = yaml.slice(yaml.indexOf('    ReviewMistake:'));
  const enumLine = /enum: \[([^\]]+)\]/.exec(block)[1];
  const codes = enumLine.split(',').map((s) => s.trim());
  assert.deepEqual([...MISTAKE_CODES].sort(), codes.sort());
});

test('every code and OTHER has a ru and an en text with the same placeholders', () => {
  for (const code of [...MISTAKE_CODES, 'OTHER']) {
    assert.equal(typeof ru[code], 'string', `ru mistakes.${code}`);
    assert.equal(typeof en[code], 'string', `en mistakes.${code}`);
    assert.ok(ru[code].length > 0 && en[code].length > 0, code);
    assert.deepEqual(placeholders(ru[code]), placeholders(en[code]), code);
  }
});

test('the values the module fills are exactly the placeholders of the text', () => {
  for (const code of MISTAKE_CODES) {
    const { key, values } = mistakeMessage({ code, detail: SAMPLE[code] }, fmt);
    assert.equal(key, `mistakes.${code}`);
    assert.deepEqual(Object.keys(values).sort(), placeholders(en[code]), code);
  }
});

test('numbers come from detail: money through the formatter, bps as percent, loss as its size', () => {
  const t = (key, v) => interpolate(en[key.slice('mistakes.'.length)], v);
  assert.equal(mistakeText({ code: 'B6_AVERAGING_DOWN', detail: SAMPLE.B6_AVERAGING_DOWN }, t, fmt),
    'Added at 90.00 to a holding that cost 100.00: a small mistake became a big position.');
  assert.match(mistakeText({ code: 'B1_CHASING_A_MOVE', detail: SAMPLE.B1_CHASING_A_MOVE }, t, fmt), /\+14%/);
  assert.match(mistakeText({ code: 'B8_SIZE_AFTER_LOSS', detail: SAMPLE.B8_SIZE_AFTER_LOSS }, t, fmt), /loss of 12\.50\./);
  assert.match(mistakeText({ code: 'B10_REVENGE', detail: SAMPLE.B10_REVENGE }, t, fmt), /^A new entry 2 min after a loss of 5\.00 /);
  assert.match(mistakeText({ code: 'B7_NO_EXIT_PLAN', detail: SAMPLE.B7_NO_EXIT_PLAN }, t, fmt), /^6 of 10 /);
});

test('an unknown code, or a detail missing a needed number, falls back to the generic text', () => {
  const seen = [];
  const t = (key, v) => (seen.push([key, v]), key);
  assert.equal(mistakeText({ code: 'B5_EARLY_RISE', detail: 'x=1' }, t, fmt), 'mistakes.OTHER');
  assert.equal(mistakeText({ code: 'B6_AVERAGING_DOWN', detail: 'price=9000' }, t, fmt), 'mistakes.OTHER');
  assert.deepEqual(seen.map(([, v]) => v), [{}, {}]);
});

test('detail parsing: integer key=value pairs, anything else skipped', () => {
  assert.deepEqual(parseDetail(' qty=3  loss=-500 bad note=x 1=2 '), { qty: 3, loss: -500 });
  assert.deepEqual(parseDetail(''), {});
});

test('no Latin letters in the Russian mistake texts', () => {
  for (const [code, s] of Object.entries(ru)) {
    assert.doesNotMatch(s.replace(/\{\{[^}]*\}\}/g, ''), /[A-Za-z]/, code);
  }
});
