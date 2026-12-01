import { describe, expect, it } from 'vitest';
import ru from './ru.json';
import en from './en.json';

// ADR-0014: ru and en carry the same {{placeholders}} for every key, and i18next plural families are complete
// (ru: one/few/many/other, en: one/other) wherever a key uses any plural suffix. Same rule as the mobile client.
const flatten = (o: object, p = ''): [string, string][] =>
  Object.entries(o).flatMap(([k, v]) =>
    typeof v === 'object' && v !== null ? flatten(v, `${p}${k}.`) : [[`${p}${k}`, String(v)] as [string, string]],
  );

// `{{name}}` and `{{name, format}}` both name the variable `name`.
const placeholders = (s: string): string[] =>
  [...new Set([...s.matchAll(/\{\{\s*([^},\s]+)[^}]*\}\}/g)].map((m) => m[1] ?? ''))].sort();

const SUFFIXES = ['zero', 'one', 'two', 'few', 'many', 'other'];
const REQUIRED: Record<'ru' | 'en', string[]> = { ru: ['one', 'few', 'many', 'other'], en: ['one', 'other'] };
const pluralBase = (key: string): string | null => {
  const m = key.match(/^(.*)_([a-z]+)$/);
  return m && SUFFIXES.includes(m[2] ?? '') ? (m[1] ?? null) : null;
};

const ruMap = new Map(flatten(ru));
const enMap = new Map(flatten(en));

describe('i18n placeholders', () => {
  it('placeholder sets match between ru and en for every shared key', () => {
    const bad: string[] = [];
    for (const [key, ruValue] of ruMap) {
      const enValue = enMap.get(key);
      if (enValue === undefined) continue;
      const a = placeholders(ruValue);
      const b = placeholders(enValue);
      if (a.join() !== b.join()) bad.push(`${key}: ru {${a}} vs en {${b}}`);
    }
    expect(bad).toEqual([]);
  });

  it('ru-only plural forms carry the same placeholders as the ru _other form', () => {
    const bad: string[] = [];
    for (const [key, value] of ruMap) {
      const base = pluralBase(key);
      if (!base || enMap.has(key)) continue;
      const other = ruMap.get(`${base}_other`);
      if (other === undefined) continue;
      const a = placeholders(value);
      const b = placeholders(other);
      if (a.join() !== b.join()) bad.push(`${key}: {${a}} vs ${base}_other {${b}}`);
    }
    expect(bad).toEqual([]);
  });

  it('plural families are complete in both languages', () => {
    const bases = new Set([...ruMap.keys(), ...enMap.keys()].map(pluralBase).filter((b): b is string => !!b));
    const missing: string[] = [];
    for (const base of bases) {
      for (const [lang, map] of [['ru', ruMap], ['en', enMap]] as const) {
        for (const form of REQUIRED[lang]) {
          if (!map.has(`${base}_${form}`)) missing.push(`${lang}: ${base}_${form}`);
        }
      }
    }
    expect(missing).toEqual([]);
  });

  it('the placeholder parser reads plain and formatted placeholders', () => {
    expect(placeholders('в заявках {{amount}}')).toEqual(['amount']);
    expect(placeholders('{{ n }} of {{total, number}} and {{n}}')).toEqual(['n', 'total']);
    expect(placeholders('no placeholders')).toEqual([]);
    expect(pluralBase('book.orders_few')).toBe('book.orders');
    expect(pluralBase('book.orders')).toBeNull();
    expect(pluralBase('app.my_plan')).toBeNull();
  });
});
