import { describe, expect, it } from 'vitest';
import type { ConditionalKind } from './api/client';
import { fieldsFor, type ConditionalField } from './m2a';
import { parseToMinor } from './money';
import { conditionalBody, isOptional, isValid, parseFields, type FieldTexts } from './stopForm';

const SCALE = 2; // price scale: "1.5" → 150
const KINDS: ConditionalKind[] = ['STOP_LIMIT', 'STOP_MARKET', 'TRAILING_TP', 'TP_SL'];
const TEXT: Record<ConditionalField, string> = {
  triggerPrice: '100',
  limitPrice: '99.5',
  activationPrice: '120',
  offset: '1.25',
  protectiveSpread: '0.5',
};
const MINOR: Record<ConditionalField, number> = {
  triggerPrice: 10_000,
  limitPrice: 9_950,
  activationPrice: 12_000,
  offset: 125,
  protectiveSpread: 50,
};

const allTexts = (kind: ConditionalKind): FieldTexts => Object.fromEntries(fieldsFor(kind).map((f) => [f, TEXT[f]]));
const without = (texts: FieldTexts, f: ConditionalField, value = ''): FieldTexts => ({ ...texts, [f]: value });
const body = (kind: ConditionalKind, texts: FieldTexts, qtyUnits = 3) =>
  conditionalBody({ instrument: 'AMBER-SPARK', kind, side: 'SELL', qtyUnits, parsed: parseFields(kind, texts, SCALE) });

describe('isOptional', () => {
  it('the protective spread always, the limit price only for TP_SL, nothing else', () => {
    for (const kind of KINDS) {
      expect(isOptional(kind, 'protectiveSpread')).toBe(true);
      expect(isOptional(kind, 'limitPrice')).toBe(kind === 'TP_SL');
      for (const f of ['triggerPrice', 'activationPrice', 'offset'] as const) expect(isOptional(kind, f)).toBe(false);
    }
  });
});

describe.each(KINDS)('%s', (kind) => {
  const fields = fieldsFor(kind);
  const required = fields.filter((f) => !isOptional(kind, f));
  const optional = fields.filter((f) => isOptional(kind, f));

  it('all fields: parsed at the price scale, valid, all in the body', () => {
    const parsed = parseFields(kind, allTexts(kind), SCALE);
    expect(parsed).toEqual(Object.fromEntries(fields.map((f) => [f, MINOR[f]])));
    expect(isValid(kind, parsed, 3)).toBe(true);
    expect(body(kind, allTexts(kind))).toEqual({
      instrument: 'AMBER-SPARK',
      kind,
      side: 'SELL',
      qty: 3,
      ...Object.fromEntries(fields.map((f) => [f, MINOR[f]])),
    });
  });

  it('only the fields of the kind are parsed, even if others were typed', () => {
    const parsed = parseFields(kind, { ...TEXT }, SCALE);
    expect(Object.keys(parsed).sort()).toEqual([...fields].sort());
  });

  it.each(required)('a missing required %s: invalid', (f) => {
    expect(isValid(kind, parseFields(kind, without(allTexts(kind), f), SCALE), 3)).toBe(false);
    expect(isValid(kind, parseFields(kind, without(allTexts(kind), f, '   '), SCALE), 3)).toBe(false);
    const { [f]: _dropped, ...rest } = allTexts(kind);
    expect(isValid(kind, parseFields(kind, rest, SCALE), 3)).toBe(false);
  });

  it.each(fields)('an unparsable %s: invalid, even when optional', (f) => {
    for (const bad of ['abc', '1.234', '-1']) {
      const parsed = parseFields(kind, without(allTexts(kind), f, bad), SCALE);
      expect(parsed[f]).toBeNull();
      expect(isValid(kind, parsed, 3)).toBe(false);
    }
  });

  it.each(optional)('an empty optional %s: valid and left out of the body', (f) => {
    const texts = without(allTexts(kind), f, ' ');
    const parsed = parseFields(kind, texts, SCALE);
    expect(parsed[f]).toBeUndefined();
    expect(isValid(kind, parsed, 3)).toBe(true);
    expect(body(kind, texts)).not.toHaveProperty(f);
  });

  it('qty 0: invalid with every field present', () => {
    const parsed = parseFields(kind, allTexts(kind), SCALE);
    expect(isValid(kind, parsed, parseToMinor('0', 0))).toBe(false);
    expect(isValid(kind, parsed, parseToMinor('1', 0))).toBe(true);
  });
});
