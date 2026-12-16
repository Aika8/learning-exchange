import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { ApiError, call, errorKey, unwrap } from '../src/api/result.ts';

const codeOf = (r) => {
  try {
    unwrap(r);
  } catch (e) {
    assert.ok(e instanceof ApiError);
    return e.code;
  }
  assert.fail('unwrap did not throw');
};

const known = new Set(Object.keys(JSON.parse(readFileSync(new URL('../src/i18n/en.json', import.meta.url))).errors));

test('unwrap returns the data of a successful response', () => {
  assert.deepEqual(unwrap({ data: { id: 1 }, response: { status: 200 } }), { id: 1 });
});

test('a Problem code wins over the status', () => {
  assert.equal(codeOf({ error: { code: 'INSUFFICIENT_FUNDS' }, response: { status: 422 } }), 'INSUFFICIENT_FUNDS');
  assert.equal(codeOf({ error: { code: 'NO_LIQUIDITY' }, response: { status: 503 } }), 'NO_LIQUIDITY');
  assert.equal(codeOf({ error: { code: 'UNKNOWN_ORDER' } }), 'UNKNOWN_ORDER');
});

test('no body: neither data nor error', () => {
  assert.equal(codeOf({}), 'BAD_REQUEST');
  assert.equal(codeOf({ response: { status: 400 } }), 'BAD_REQUEST');
});

test('a 5xx without a code is SERVER, a 401 without a code is UNAUTHORIZED', () => {
  assert.equal(codeOf({ error: 'Bad Gateway', response: { status: 502 } }), 'SERVER');
  assert.equal(codeOf({ response: { status: 500 } }), 'SERVER');
  assert.equal(codeOf({ error: {}, response: { status: 401 } }), 'UNAUTHORIZED');
  assert.equal(codeOf({ error: {}, response: { status: 404 } }), 'BAD_REQUEST');
});

test('call: a thrown fetch becomes NETWORK', async () => {
  await assert.rejects(call(Promise.reject(new TypeError('fetch failed'))), (e) => e instanceof ApiError && e.code === 'NETWORK');
});

test('call passes an ApiError through unchanged', async () => {
  const original = new ApiError('NOT_OWNER');
  await assert.rejects(call(Promise.reject(original)), (e) => e === original);
  await assert.rejects(call(Promise.resolve({ error: { code: 'NOT_OPEN' } })), (e) => e instanceof ApiError && e.code === 'NOT_OPEN');
  assert.equal(await call(Promise.resolve({ data: 7 })), 7);
});

test('ApiError carries its code as a field and as the message', () => {
  const e = new ApiError('INVALID_AMOUNT');
  assert.equal(e.code, 'INVALID_AMOUNT');
  assert.equal(e.message, 'INVALID_AMOUNT');
  assert.ok(e instanceof Error);
});

test('errorKey: known code, unknown code, not an ApiError', () => {
  assert.equal(errorKey(new ApiError('INSUFFICIENT_FUNDS'), known), 'errors.INSUFFICIENT_FUNDS');
  assert.equal(errorKey(new ApiError('SERVER'), known), 'errors.SERVER');
  assert.equal(errorKey(new ApiError('SOMETHING_NEW'), known), 'errors.BAD_REQUEST');
  assert.equal(errorKey(new TypeError('boom'), known), 'errors.NETWORK');
  assert.equal(errorKey(undefined, known), 'errors.NETWORK');
  assert.equal(errorKey(new ApiError('NETWORK'), ['NETWORK']), 'errors.NETWORK');
});
