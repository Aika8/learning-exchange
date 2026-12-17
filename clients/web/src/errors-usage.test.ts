import { describe, expect, it } from 'vitest';

// Read as text through Vite's `?raw` (the web client has no Node typings, so no `fs`).
const sources = import.meta.glob<string>('./components/*.tsx', { query: '?raw', import: 'default', eager: true });

/**
 * Named exceptions. StopsList translates a rejection code stored on a conditional order, with the code itself
 * as the fallback; it is not an error thrown by a call, so it does not go through useErrorText (LE-266).
 */
const TEMPLATE_KEY_ALLOWED = new Set(['./components/StopsList.tsx']);

const TEMPLATE_KEY = /`errors\.\$\{/;
// t('errors.X', 'English text') or t("errors.X", `text`): a hard-coded default instead of the catalogue.
const DEFAULT_TEXT = /\bt\(\s*(['"`])errors\.[^'"`]*\1\s*,\s*['"`]/;

const offenders = (re: RegExp, allowed: ReadonlySet<string> = new Set()) =>
  Object.entries(sources)
    .filter(([path, text]) => !allowed.has(path) && re.test(text))
    .map(([path]) => path);

describe('panels show errors through useErrorText', () => {
  it('reads the component sources', () => {
    expect(Object.keys(sources).length).toBeGreaterThan(10);
    expect(Object.keys(sources)).toContain('./components/OrderForm.tsx');
  });

  it('no component builds an errors. key from a template string', () => {
    expect(offenders(TEMPLATE_KEY, TEMPLATE_KEY_ALLOWED)).toEqual([]);
  });

  it('no component passes an English default text to an errors. key', () => {
    expect(offenders(DEFAULT_TEXT)).toEqual([]);
  });

  it('the patterns catch the old forms', () => {
    expect(TEMPLATE_KEY.test("t(`errors.${e instanceof ApiError ? e.code : 'NETWORK'}`)")).toBe(true);
    expect(DEFAULT_TEXT.test("t('errors.NETWORK', 'Network error')")).toBe(true);
    expect(DEFAULT_TEXT.test("t(errorKey(e, KNOWN))")).toBe(false);
  });
});
