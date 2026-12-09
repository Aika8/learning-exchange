// AUTO-20261205-5: a fractional input truncates toward zero; the sign comes from the truncated value.
import { describe, expect, it } from 'vitest';
import { bpsPercent } from './m2a';
import { signedPercent, x100 } from './m2b';
import { rText } from './m2c';

describe('fraction texts', () => {
  it('bpsPercent drops the fraction instead of printing a second decimal point', () => {
    expect(bpsPercent(0.4, 'en')).toBe('0');
    expect(bpsPercent(150.5, 'en')).toBe('1.5');
    expect(bpsPercent(1450.9, 'en')).toBe('14.5');
    expect(bpsPercent(-150.5, 'en')).toBe('-1.5');
  });

  it('x100 has no sign for a value that truncates to zero', () => {
    expect(x100(-0.4, 'en')).toBe('0');
    expect(x100(-50.7, 'en')).toBe('−0.5');
    expect(x100(1250.3, 'en')).toBe('12.5');
  });

  it('signedPercent has no sign for a value that truncates to zero', () => {
    expect(signedPercent(0.4, 'en')).toBe('0');
    expect(signedPercent(-0.4, 'en')).toBe('0');
    expect(signedPercent(1250.6, 'en')).toBe('+12.5');
    expect(signedPercent(-300.2, 'en')).toBe('−3');
  });

  it('rText has no plus for a value that truncates to zero', () => {
    expect(rText(0.4, 'en')).toBe('0 R');
    expect(rText(-0.4, 'en')).toBe('0 R');
    expect(rText(150.5, 'en')).toBe('+1.5 R');
    expect(rText(-150.5, 'en')).toBe('−1.5 R');
  });

  it('integer inputs keep their text', () => {
    expect(bpsPercent(1000, 'en')).toBe('10');
    expect(bpsPercent(1205, 'en')).toBe('12.05');
    expect(x100(-50, 'en')).toBe('−0.5');
    expect(signedPercent(0, 'en')).toBe('0');
    expect(rText(0, 'en')).toBe('0 R');
    expect(rText(null, 'en')).toBe('—');
  });
});
