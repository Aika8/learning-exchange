import { test } from 'node:test';
import assert from 'node:assert/strict';
import { dividendMarks, dividendStatus, insiderSide, localName, orDash, pastReports, reportTone, surpriseTone } from '../src/company.ts';

test('surprise sign: beat positive, exact consensus positive, miss negative', () => {
  assert.equal(surpriseTone(1250), 'positive');
  assert.equal(surpriseTone(0), 'positive');
  assert.equal(surpriseTone(-1), 'negative');
});

test('past report colour: eps against consensus eps', () => {
  assert.equal(reportTone({ eps: 120, consensusEps: 100 }), 'positive');
  assert.equal(reportTone({ eps: 100, consensusEps: 100 }), 'positive');
  assert.equal(reportTone({ eps: 99, consensusEps: 100 }), 'negative');
  assert.equal(reportTone({ eps: -5, consensusEps: -10 }), 'positive');
});

test('past reports: newest quarter first, input untouched, none → empty', () => {
  const reports = [
    { ts: 100, season: 1 },
    { ts: 300, season: 3 },
    { ts: 200, season: 2 },
  ];
  const copy = structuredClone(reports);
  assert.deepEqual(pastReports(reports).map((r) => r.season), [3, 2, 1]);
  assert.deepEqual(reports, copy);
  assert.deepEqual(pastReports([]), []);
  assert.deepEqual(pastReports(undefined), []);
  assert.deepEqual(pastReports(null), []);
});

test('chart marks: ex-date always, record and pay dates only when known', () => {
  assert.deepEqual(dividendMarks([]), []);
  assert.deepEqual(
    dividendMarks([
      { exDate: 10, recordDate: 11, payDate: 15, perShare: 50 },
      { exDate: 20, recordDate: null, payDate: null, perShare: 7 },
      { exDate: 30, payDate: 32, perShare: 9 },
    ]),
    [
      { at: 10, perShare: 50, kind: 'ex' },
      { at: 11, perShare: 50, kind: 'record' },
      { at: 15, perShare: 50, kind: 'pay' },
      { at: 20, perShare: 7, kind: 'ex' },
      { at: 30, perShare: 9, kind: 'ex' },
      { at: 32, perShare: 9, kind: 'pay' },
    ],
  );
});

test('dividend status and insider side', () => {
  assert.deepEqual(dividendStatus(true), { key: 'company.paid', tone: 'positive' });
  assert.deepEqual(dividendStatus(false), { key: 'company.planned', tone: 'warning' });
  assert.deepEqual(insiderSide('BUY'), { key: 'company.insiderBuy', tone: 'bid' });
  assert.deepEqual(insiderSide('SELL'), { key: 'company.insiderSell', tone: 'ask' });
});

test('missing amounts show a dash, zero is formatted; name follows the language', () => {
  const fmt = (v) => `#${v}`;
  assert.equal(orDash(null, fmt), '—');
  assert.equal(orDash(undefined, fmt), '—');
  assert.equal(orDash(0, fmt), '#0');
  assert.equal(orDash(-1500, fmt), '#-1500');
  const name = { ru: 'Шёлк', en: 'Silk' };
  assert.equal(localName(name, 'ru'), 'Шёлк');
  assert.equal(localName(name, 'ru-KZ'), 'Шёлк');
  assert.equal(localName(name, 'en'), 'Silk');
  assert.equal(localName(name, 'kk'), 'Silk');
});
