import { test } from 'node:test';
import assert from 'node:assert/strict';
import { amountRole, columns, drawable, fallbackKey, langOf, originKey, routeOf } from '../src/genui.ts';

test('unknown block types and blocks without their data are skipped, the rest keep their order', () => {
  const d = drawable([
    { type: 'summary', title: 'Всего', amount: { value: 1250, asset: 'SPARK' } },
    { type: 'table', title: 'from a newer server', rows: [] },
    { type: 'summary', title: 'no amount', amount: null },
    { type: 'list', title: 'Даты', source: 'coupons.upcoming', rows: [{ label: 'GBND-SPARK', qty: 5 }] },
    { type: 'list', title: 'no rows', rows: null },
    { type: 'chart', title: 'SILK', asset: 'SPARK', points: [{ at: 0, value: 1 }] },
    { type: 'text', text: 'Ответ' },
    { type: 'text', text: '' },
  ]);
  assert.deepEqual(d.map((x) => x.kind), ['summary', 'list', 'chart', 'text']);
  assert.equal(d[1].kind === 'list' && d[1].rows.length, 1);
  assert.deepEqual(drawable(undefined), []);
});

test('a button only goes to an existing screen; an unknown target or a missing label drops it', () => {
  assert.deepEqual(routeOf('statement'), { pathname: '/statement' });
  assert.deepEqual(routeOf('bonds', 'GBND-SPARK'), { pathname: '/bonds', params: { id: 'GBND-SPARK' } });
  assert.deepEqual(routeOf('statement', 'SILK-SPARK'), { pathname: '/statement' }, 'a screen without an id ignores it');
  assert.equal(routeOf('order'), null);
  assert.equal(routeOf('https://example.com'), null);
  assert.equal(routeOf(null), null);
  const d = drawable([
    { type: 'button', title: 'Облигации', target: 'bonds' },
    { type: 'button', title: 'Купить', target: 'buy-now' },
    { type: 'button', title: null, target: 'home' },
  ]);
  assert.deepEqual(d, [{ kind: 'button', title: 'Облигации', route: { pathname: '/bonds' } }]);
});

test('chart dots: lowest close at the minimum height, highest at full height, flat series at half', () => {
  assert.deepEqual(columns([{ at: 0, value: 100 }, { at: 1, value: 150 }, { at: 2, value: 200 }], 104), [4, 54, 104]);
  assert.deepEqual(columns([{ at: 0, value: 7 }, { at: 1, value: 7 }], 100), [50, 50]);
  assert.deepEqual(columns([], 100), []);
});

test('origin, fallback reason and language map to i18n keys and the request language', () => {
  assert.equal(originKey('CLAUDE'), 'ask.origin.CLAUDE');
  assert.equal(originKey('RULES'), 'ask.origin.RULES');
  assert.equal(originKey('TEXT'), 'ask.origin.TEXT');
  assert.equal(originKey('SOMETHING_NEW'), 'ask.origin.TEXT');
  assert.equal(fallbackKey('MODEL_ERROR'), 'ask.fallback.MODEL_ERROR');
  assert.equal(fallbackKey(null), null);
  assert.equal(fallbackKey('NEW_REASON'), null);
  assert.equal(langOf('en-GB'), 'en');
  assert.equal(langOf('ru'), 'ru');
  assert.equal(langOf('kk'), 'ru');
});

test('a holding or trade amount is a per-unit price, a coupon amount is the total of the row', () => {
  assert.equal(amountRole('portfolio.positions'), 'price');
  assert.equal(amountRole('trades.recent'), 'price');
  assert.equal(amountRole('coupons.upcoming'), 'total');
  assert.equal(amountRole(null), 'total');
});
