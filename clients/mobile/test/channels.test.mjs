import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Channels } from '../src/api/channels.ts';

test('two handlers on one channel: one subscribe, unsubscribe only after both are removed', () => {
  const c = new Channels();
  const a = c.add('trades.SPARK', () => {});
  const b = c.add('trades.SPARK', () => {});
  assert.equal(a.first, true);
  assert.equal(b.first, false);
  assert.deepEqual(a.remove(), { last: false });
  assert.deepEqual(c.channels(), ['trades.SPARK']);
  assert.deepEqual(b.remove(), { last: true });
  assert.deepEqual(c.channels(), []);
});

test('removing the same subscription twice does not unsubscribe a later one', () => {
  const c = new Channels();
  const a = c.add('book.SPARK', () => {});
  assert.deepEqual(a.remove(), { last: true });
  const b = c.add('book.SPARK', () => {});
  assert.equal(b.first, true);
  assert.deepEqual(a.remove(), { last: false });
  assert.deepEqual(c.channels(), ['book.SPARK']);
});

test('channels() lists what to re-subscribe after a reconnect', () => {
  const c = new Channels();
  c.add('book.SPARK', () => {});
  c.add('trades.SPARK', () => {});
  c.add('book.SPARK', () => {});
  const gone = c.add('portfolio', () => {});
  gone.remove();
  assert.deepEqual(c.channels().sort(), ['book.SPARK', 'trades.SPARK']);
});

test('dispatch calls the handlers of the message channel with its data', () => {
  const c = new Channels();
  const got = [];
  c.add('trades.SPARK', (d) => got.push(['a', d]));
  c.add('trades.SPARK', (d) => got.push(['b', d]));
  c.add('book.SPARK', (d) => got.push(['book', d]));
  c.dispatch(JSON.stringify({ channel: 'trades.SPARK', data: { price: 10_500 } }));
  assert.deepEqual(got, [['a', { price: 10_500 }], ['b', { price: 10_500 }]]);
});

test('dispatch ignores error-only, broken and unknown-channel messages without throwing', () => {
  const c = new Channels();
  let calls = 0;
  c.add('trades.SPARK', () => calls++);
  c.dispatch(JSON.stringify({ channel: 'trades.SPARK', error: { code: 'FORBIDDEN' } }));
  c.dispatch('{not json');
  c.dispatch('null');
  c.dispatch('42');
  c.dispatch(JSON.stringify({ channel: 'nobody', data: 1 }));
  assert.equal(calls, 0);
});
