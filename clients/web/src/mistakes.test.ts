import { describe, expect, it } from 'vitest';
import ru from './i18n/ru.json';
import en from './i18n/en.json';
import { MISTAKE_CODES, groupMistakes, mistakeKey, parseDetail } from './mistakes';

describe('parseDetail', () => {
  it('reads key=value pairs separated by spaces', () => {
    expect(parseDetail('qty=30 median=10 lossAgoMs=60000 loss=-500')).toEqual({
      qty: '30',
      median: '10',
      lossAgoMs: '60000',
      loss: '-500',
    });
  });
  it('skips pieces without a key and tolerates extra spaces', () => {
    expect(parseDetail('  held=5  junk =x covered=0 ')).toEqual({ held: '5', covered: '0' });
    expect(parseDetail('')).toEqual({});
  });
});

describe('groupMistakes', () => {
  it('one row per code with count, distinct instruments and the latest time', () => {
    const rows = groupMistakes([
      { code: 'B10_REVENGE', instrument: 'ORE', at: 100 },
      { code: 'B1_CHASING_A_MOVE', instrument: 'GLOW', at: 150 },
      { code: 'B10_REVENGE', instrument: 'AMBER', at: 300 },
      { code: 'B10_REVENGE', instrument: 'ORE', at: 200 },
    ]);
    expect(rows).toEqual([
      { code: 'B10_REVENGE', count: 3, instruments: ['AMBER', 'ORE'], latest: 300 },
      { code: 'B1_CHASING_A_MOVE', count: 1, instruments: ['GLOW'], latest: 150 },
    ]);
  });
  it('an empty list has no rows', () => {
    expect(groupMistakes([])).toEqual([]);
  });
});

describe('mistakeKey', () => {
  it('known codes have their own key, unknown codes fall back to OTHER', () => {
    expect(mistakeKey('B6_AVERAGING_DOWN')).toBe('mistakes.B6_AVERAGING_DOWN');
    expect(mistakeKey('B5_EARLY_RISE')).toBe('mistakes.OTHER');
    expect(mistakeKey('title')).toBe('mistakes.OTHER');
  });
  it('every known code and the fallback have a ru and en text', () => {
    const texts = (o: { mistakes?: Record<string, string> }) => o.mistakes ?? {};
    for (const code of [...MISTAKE_CODES, 'OTHER']) {
      expect(texts(ru)[code], `ru ${code}`).toBeTruthy();
      expect(texts(en)[code], `en ${code}`).toBeTruthy();
    }
  });
});
