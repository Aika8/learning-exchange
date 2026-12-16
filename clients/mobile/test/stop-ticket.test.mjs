import { test } from 'node:test';
import assert from 'node:assert/strict';
import { conditionalBody, kindFor } from '../src/stopTicket.ts';
import { parseToMinor } from '../src/money.ts';

// The web rule, loaded by a computed URL: a static import would pull the web client's sources (and its
// openapi-fetch / Vite types, not installed here) into this package's `tsc --noEmit`.
const webM2a = new URL('../../web/src/m2a.ts', import.meta.url).href;
const { fieldsFor } = await import(webM2a);

const scales = { priceScale: 2, qtyScale: 0 };
const empty = { qty: '', trigger: '', limit: '', activation: '', offset: '', protective: '' };
const body = (kind, texts) => conditionalBody(kind, 'SELL', { ...empty, ...texts }, scales, 'SPARK-KZT', parseToMinor);
const base = (kind) => ({ instrument: 'SPARK-KZT', kind, side: 'SELL', qty: 3 });

const complete = {
  STOP_MARKET: { qty: '3', trigger: '95' },
  STOP_LIMIT: { qty: '3', trigger: '95', limit: '94.50' },
  TRAILING_TP: { qty: '3', activation: '110', offset: '1.5', protective: '0.25' },
  TP_SL: { qty: '3', trigger: '95', limit: '94.50', activation: '110', offset: '1.5', protective: '0.25' },
};
const required = { STOP_MARKET: 'trigger', STOP_LIMIT: 'limit', TRAILING_TP: 'activation', TP_SL: 'trigger' };

test('kind: stop-loss is the chosen stop kind, take-profit is trailing, both is TP_SL', () => {
  assert.equal(kindFor('SL', 'STOP_MARKET'), 'STOP_MARKET');
  assert.equal(kindFor('SL', 'STOP_LIMIT'), 'STOP_LIMIT');
  assert.equal(kindFor('TP', 'STOP_LIMIT'), 'TRAILING_TP');
  assert.equal(kindFor('TPSL', 'STOP_MARKET'), 'TP_SL');
});

test('complete input gives the request in minor units', () => {
  assert.deepEqual(body('STOP_MARKET', complete.STOP_MARKET), { ...base('STOP_MARKET'), triggerPrice: 9500 });
  assert.deepEqual(body('STOP_LIMIT', complete.STOP_LIMIT), { ...base('STOP_LIMIT'), triggerPrice: 9500, limitPrice: 9450 });
  assert.deepEqual(body('TRAILING_TP', complete.TRAILING_TP), { ...base('TRAILING_TP'), activationPrice: 11000, offset: 150, protectiveSpread: 25 });
  assert.deepEqual(body('TP_SL', complete.TP_SL), {
    ...base('TP_SL'), triggerPrice: 9500, limitPrice: 9450, activationPrice: 11000, offset: 150, protectiveSpread: 25,
  });
});

test('empty offset and protective spread mean 0; empty TP_SL limit means 0 (market stop leg)', () => {
  assert.deepEqual(body('TRAILING_TP', { qty: '3', activation: '110' }), { ...base('TRAILING_TP'), activationPrice: 11000, offset: 0, protectiveSpread: 0 });
  assert.deepEqual(body('TP_SL', { qty: '3', trigger: '95', activation: '110' }), {
    ...base('TP_SL'), triggerPrice: 9500, limitPrice: 0, activationPrice: 11000, offset: 0, protectiveSpread: 0,
  });
  assert.equal(body('TRAILING_TP', { qty: '3', activation: '110', offset: 'x' }), null);
});

for (const kind of Object.keys(complete)) {
  test(`${kind}: a missing required price gives null`, () => {
    assert.equal(body(kind, { ...complete[kind], [required[kind]]: '' }), null);
  });
  test(`${kind}: an unparsable quantity gives null`, () => {
    assert.equal(body(kind, { ...complete[kind], qty: 'abc' }), null);
  });
  test(`${kind}: every price field the mobile body sets is one the web client asks for`, () => {
    const set = Object.keys(body(kind, complete[kind])).filter((k) => !['instrument', 'kind', 'side', 'qty'].includes(k));
    const web = fieldsFor(kind);
    for (const f of set) assert.ok(web.includes(f), `${kind}: mobile sets ${f}, web fieldsFor has ${web.join(', ')}`);
  });
}
