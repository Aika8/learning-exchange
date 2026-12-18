import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { join } from 'node:path';

// LE-278: screens translate server enums with dynamic keys (t(`status.${o.status}`)), which the key test in
// i18n.test.mjs cannot see. Each prefix below names the schema (or schema.field) the code translates; its
// string-literal union is read from the generated src/api/schema.d.ts, and every value needs a label in ru and en.
const ENUM_PREFIXES = {
  status: 'Order.status',
  kind: 'Instrument.kind',
  cstate: 'ConditionalOrder.state',
  ckind: 'ConditionalOrder.kind',
  skind: 'StatementLine.kind',
  role: 'InsiderTrade.role',
  regime: 'Macro.regime',
  calkind: 'CalendarEntry.kind',
  bondStatus: 'Bond.status',
  marketState: 'MarketState',
  mood: 'Mood',
  fundKind: 'Fund.kind',
  fundKindHint: 'Fund.kind',
};

// Values a prefix never translates, with the reason (src/statement.ts titleKey: a TRADE row is titled buy / sell).
const NOT_TRANSLATED = { skind: ['TRADE'] };

// Dynamic key prefixes (t(`x.${…}`), or a key a helper returns) whose values are not API enums (ids, rejection codes, local keys); checked elsewhere or by hand.
const NOT_ENUMS = ['achievements', 'chart', 'errors', 'mistakes', 'stops', 'units'];

const schemaSrc = readFileSync(new URL('../src/api/schema.d.ts', import.meta.url), 'utf8');
const load = (l) => JSON.parse(readFileSync(new URL(`../src/i18n/${l}.json`, import.meta.url)));
const keys = (o, p = '') => Object.entries(o).flatMap(([k, v]) => (typeof v === 'object' ? keys(v, `${p}${k}.`) : [`${p}${k}`]));

/** The text of one components.schemas entry: a one-line union, or the object block up to its closing brace. */
function schemaBody(name) {
  const line = schemaSrc.match(new RegExp(`^ {8}${name}: (.+)$`, 'm'));
  assert.ok(line, `schema ${name} not found in schema.d.ts`);
  if (line[1] !== '{') return line[1];
  const start = line.index + line[0].length;
  const end = schemaSrc.indexOf('\n        };', start);
  return schemaSrc.slice(start, end);
}

/** The string-literal union values of `Schema` or `Schema.field`, following components["schemas"]["X"] refs. */
function enumValues(ref) {
  const [name, field] = ref.split('.');
  let type = schemaBody(name);
  if (field) {
    const m = type.match(new RegExp(`^ {12}${field}\\??: (.+);$`, 'm'));
    assert.ok(m, `field ${ref} not found in schema.d.ts`);
    type = m[1];
  }
  type = type.replace(/;$/, '');
  const named = type.match(/^components\["schemas"\]\["(\w+)"\]$/);
  if (named) return enumValues(named[1]);
  assert.match(type, /^"[^"]+"( \| "[^"]+")*$/, `${ref} is not a string-literal union: ${type}`);
  return [...type.matchAll(/"([^"]+)"/g)].map((v) => v[1]);
}

test('every API enum value the screens translate has a label in ru and en', () => {
  for (const lang of ['ru', 'en']) {
    const known = new Set(keys(load(lang)));
    const missing = [];
    for (const [prefix, ref] of Object.entries(ENUM_PREFIXES)) {
      for (const v of enumValues(ref)) {
        if ((NOT_TRANSLATED[prefix] ?? []).includes(v)) continue;
        if (!known.has(`${prefix}.${v}`)) missing.push(`${prefix}.${v}`);
      }
    }
    assert.deepEqual(missing, [], `${lang}.json misses labels: ${missing.join(', ')}`);
  }
});

test('the enum parser reads both inline and named unions', () => {
  assert.deepEqual(enumValues('Macro.regime'), ['CALM', 'STORM']);
  assert.ok(enumValues('Order.status').includes('FILLED'));
});

test('every dynamic key prefix in the code is either an enum above or listed as not an enum', () => {
  const root = decodeURIComponent(new URL('../src', import.meta.url).pathname);
  const files = [];
  const walk = (d) => readdirSync(d).forEach((f) => (statSync(join(d, f)).isDirectory() ? walk(join(d, f)) : /\.tsx?$/.test(f) && files.push(join(d, f))));
  walk(root);
  const listed = new Set([...Object.keys(ENUM_PREFIXES), ...NOT_ENUMS]);
  for (const f of files) {
    if (f.endsWith('.d.ts')) continue;
    for (const m of readFileSync(f, 'utf8').matchAll(/(?:\bt\(|return |key: )`([a-zA-Z]+)\.\$\{/g)) {
      assert.ok(listed.has(m[1]), `${f}: dynamic key prefix "${m[1]}." is not in ENUM_PREFIXES or NOT_ENUMS`);
    }
  }
});
