import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';

// LE-264: a screen shows a server or network error only through useErrorText() (src/components/errorText.ts),
// so an unknown code never shows a raw key and a refusal never reads «Сервер недоступен».

const SRC = fileURLToPath(new URL('../src', import.meta.url));

function tsxFiles(dir) {
  return readdirSync(dir, { withFileTypes: true }).flatMap((d) => {
    const p = join(dir, d.name);
    if (d.isDirectory()) return tsxFiles(p);
    return d.name.endsWith('.tsx') ? [p] : [];
  });
}

const RULES = [
  {
    name: 'an errors.* key built from a template string',
    bad: /`errors\.\$\{/,
    // StopsList shows the server's rejection reason of a stop with that reason itself as the fallback (LE-264 review).
    except: new Set(['components/StopsList.tsx']),
  },
  {
    name: "errors.NETWORK shown by hand",
    bad: /t\(\s*['"]errors\.NETWORK['"]/,
    // ask.tsx is outside LE-264's paths; tracked in docs/backlog/tech-debt/2026-12-16-LE-264-1.md.
    except: new Set(['app/ask.tsx']),
  },
];

const files = tsxFiles(SRC).map((p) => ({ rel: relative(SRC, p).split('\\').join('/'), text: readFileSync(p, 'utf8') }));

test('the scan finds the screens', () => {
  assert.ok(files.some((f) => f.rel === 'app/home.tsx'));
  assert.ok(files.some((f) => f.rel === 'components/OrderTicket.tsx'));
});

for (const rule of RULES) {
  test(`no .tsx has ${rule.name}`, () => {
    const offenders = files.filter((f) => !rule.except.has(f.rel) && rule.bad.test(f.text)).map((f) => f.rel);
    assert.deepEqual(offenders, []);
  });

  test(`the exceptions for "${rule.name}" still exist and still need it`, () => {
    for (const rel of rule.except) {
      const f = files.find((x) => x.rel === rel);
      assert.ok(f, `${rel} is gone: drop its exception`);
      assert.ok(rule.bad.test(f.text), `${rel} no longer needs the exception: drop it`);
    }
  });
}

test('the patterns catch what they are meant to', () => {
  assert.ok(RULES[0].bad.test("t(`errors.${e.code}`)"));
  assert.ok(RULES[1].bad.test("{q.error ? t('errors.NETWORK') : '…'}"));
  assert.ok(!RULES[1].bad.test("t('errors.INVALID_AMOUNT')"));
});
