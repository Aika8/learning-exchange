import { describe, expect, it } from 'vitest';
import type { ConditionalKind } from './api/client';
import { conditionalBody, isValid, parseFields, type FieldTexts } from './stopForm';

const SCALE = 2;
const TEXTS: Record<'TRAILING_TP' | 'TP_SL', FieldTexts> = {
  TRAILING_TP: { activationPrice: '120', offset: '1.25', protectiveSpread: '0.5' },
  TP_SL: { triggerPrice: '100', limitPrice: '99.5', activationPrice: '120', offset: '1.25', protectiveSpread: '0.5' },
};
const body = (kind: ConditionalKind, texts: FieldTexts) =>
  conditionalBody({ instrument: 'AMBER-SPARK', kind, side: 'SELL', qtyUnits: 3, parsed: parseFields(kind, texts, SCALE) });

describe.each(['TRAILING_TP', 'TP_SL'] as const)('%s: a zero offset', (kind) => {
  it.each(['0', '0.00', '0,0', ' 0 '])('offset "%s": valid and sent as offset: 0', (zero) => {
    const texts = { ...TEXTS[kind], offset: zero };
    const parsed = parseFields(kind, texts, SCALE);
    expect(parsed.offset).toBe(0);
    expect(isValid(kind, parsed, 3)).toBe(true);
    expect(body(kind, texts)).toHaveProperty('offset', 0);
  });

  it('offset still rejects what is not a number at the scale', () => {
    for (const bad of ['abc', '-0', '0.001', '-1']) {
      const parsed = parseFields(kind, { ...TEXTS[kind], offset: bad }, SCALE);
      expect(parsed.offset).toBeNull();
      expect(isValid(kind, parsed, 3)).toBe(false);
    }
  });
});

describe('TP_SL: an explicit zero limit price means a market stop leg', () => {
  it('limitPrice "0": valid and sent as limitPrice: 0', () => {
    const texts = { ...TEXTS.TP_SL, limitPrice: '0' };
    const parsed = parseFields('TP_SL', texts, SCALE);
    expect(parsed.limitPrice).toBe(0);
    expect(isValid('TP_SL', parsed, 3)).toBe(true);
    expect(body('TP_SL', texts)).toHaveProperty('limitPrice', 0);
  });
});

describe('zero stays invalid where the contract wants a positive price', () => {
  it.each([
    ['STOP_LIMIT', 'limitPrice', { triggerPrice: '100', limitPrice: '0' }],
    ['STOP_LIMIT', 'triggerPrice', { triggerPrice: '0', limitPrice: '99' }],
    ['STOP_MARKET', 'triggerPrice', { triggerPrice: '0' }],
    ['TRAILING_TP', 'activationPrice', { ...TEXTS.TRAILING_TP, activationPrice: '0' }],
    ['TP_SL', 'triggerPrice', { ...TEXTS.TP_SL, triggerPrice: '0' }],
  ] as const)('%s %s "0": invalid', (kind, field, texts) => {
    const parsed = parseFields(kind, texts, SCALE);
    expect(parsed[field]).toBeNull();
    expect(isValid(kind, parsed, 3)).toBe(false);
  });
});
