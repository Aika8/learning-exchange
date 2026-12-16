import { describe, expect, it } from 'vitest';
import ru from '../i18n/ru.json';
import en from '../i18n/en.json';
import { ApiError, call, errorKey, unwrap } from './result';

const known = Object.keys(ru.errors);

function codeOf(f: () => unknown): string {
  try {
    f();
  } catch (e) {
    expect(e).toBeInstanceOf(ApiError);
    return (e as ApiError).code;
  }
  throw new Error('did not throw');
}

describe('unwrap', () => {
  it('returns the data of a successful response', () => {
    expect(unwrap({ data: { id: 1 }, response: { status: 200 } })).toEqual({ id: 1 });
  });

  it('throws the Problem code', () => {
    expect(codeOf(() => unwrap({ error: { code: 'INSUFFICIENT_FUNDS', message: 'x' }, response: { status: 422 } })))
      .toBe('INSUFFICIENT_FUNDS');
  });

  it('a Problem code wins over the status', () => {
    expect(codeOf(() => unwrap({ error: { code: 'MARKET_CLOSED' }, response: { status: 503 } }))).toBe('MARKET_CLOSED');
  });

  it('no body and a 4xx → BAD_REQUEST', () => {
    expect(codeOf(() => unwrap({ response: { status: 400 } }))).toBe('BAD_REQUEST');
    expect(codeOf(() => unwrap({}))).toBe('BAD_REQUEST');
  });

  it('a 5xx without a code → SERVER', () => {
    expect(codeOf(() => unwrap({ error: 'Bad Gateway', response: { status: 502 } }))).toBe('SERVER');
    expect(codeOf(() => unwrap({ response: { status: 500 } }))).toBe('SERVER');
  });

  it('a 401 without a code → UNAUTHORIZED', () => {
    expect(codeOf(() => unwrap({ error: {}, response: { status: 401 } }))).toBe('UNAUTHORIZED');
  });
});

describe('call', () => {
  it('a thrown fetch → NETWORK', async () => {
    await expect(call(Promise.reject(new TypeError('Failed to fetch')))).rejects.toMatchObject({ code: 'NETWORK' });
  });

  it('passes an ApiError through unchanged', async () => {
    const original = new ApiError('NOT_OWNER');
    await expect(call(Promise.reject(original))).rejects.toBe(original);
  });

  it('unwraps a response', async () => {
    await expect(call(Promise.resolve({ data: 7 }))).resolves.toBe(7);
    await expect(call(Promise.resolve({ response: { status: 504 } }))).rejects.toMatchObject({ code: 'SERVER' });
  });
});

describe('errorKey', () => {
  it('a known code → its key', () => {
    expect(errorKey(new ApiError('NO_LIQUIDITY'), known)).toBe('errors.NO_LIQUIDITY');
    expect(errorKey(new ApiError('SERVER'), known)).toBe('errors.SERVER');
  });

  it('an unknown code → BAD_REQUEST', () => {
    expect(errorKey(new ApiError('SOMETHING_NEW'), known)).toBe('errors.BAD_REQUEST');
  });

  it('not an ApiError → NETWORK', () => {
    expect(errorKey(new TypeError('Failed to fetch'), known)).toBe('errors.NETWORK');
    expect(errorKey(undefined, known)).toBe('errors.NETWORK');
  });

  it('every key it can return exists in both catalogues', () => {
    for (const k of ['SERVER', 'NETWORK', 'BAD_REQUEST', 'UNAUTHORIZED']) {
      expect(ru.errors).toHaveProperty(k);
      expect(en.errors).toHaveProperty(k);
    }
  });
});
