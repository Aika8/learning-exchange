import { describe, expect, it } from 'vitest';
import { bpsPercent } from './m2a';

describe('bpsPercent keeps the sign of a negative percent', () => {
  it('prints negatives with the minus sign U+2212 in en', () => {
    expect(bpsPercent(-1, 'en')).toBe('−0.01');
    expect(bpsPercent(-50, 'en')).toBe('−0.5');
    expect(bpsPercent(-100, 'en')).toBe('−1');
    expect(bpsPercent(-150, 'en')).toBe('−1.5');
    expect(bpsPercent(-1405, 'en')).toBe('−14.05');
  });

  it('prints negatives with the minus sign U+2212 in ru', () => {
    expect(bpsPercent(-1, 'ru')).toBe('−0,01');
    expect(bpsPercent(-50, 'ru')).toBe('−0,5');
    expect(bpsPercent(-100, 'ru')).toBe('−1');
    expect(bpsPercent(-150, 'ru')).toBe('−1,5');
    expect(bpsPercent(-1405, 'ru')).toBe('−14,05');
  });

  it('leaves zero and positives unchanged', () => {
    expect(bpsPercent(0, 'en')).toBe('0');
    expect(bpsPercent(0, 'ru')).toBe('0');
    expect(bpsPercent(1450, 'en')).toBe('14.5');
    expect(bpsPercent(1450, 'ru')).toBe('14,5');
  });

  it('never prints an ASCII hyphen or a negative zero', () => {
    for (const bps of [-1, -50, -99, -100, -150, -1405]) {
      expect(bpsPercent(bps, 'en')).not.toContain('-');
      expect(bpsPercent(bps, 'en').startsWith('−')).toBe(true);
    }
  });
});
